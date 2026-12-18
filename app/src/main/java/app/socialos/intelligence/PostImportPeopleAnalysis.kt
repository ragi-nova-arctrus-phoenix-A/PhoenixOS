package app.socialos.intelligence

import android.content.Context
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import app.socialos.data.RelationshipAnalysisState
import app.socialos.data.RelationshipSuggestion
import app.socialos.data.RelationshipSuggestionEvidence
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val postImportAnalysisMutex = Mutex()

/**
 * Starts evidence-backed People memory construction immediately after an import
 * has an explicit sender-to-person link. It never guesses identities and remains
 * safe to call for conversations that currently have no linked people.
 */
internal suspend fun analyseLinkedPeopleAfterImport(
    context: Context,
    conversationKey: String,
    runtime: LocalModelRuntimeAdapter
): List<LocalMemoryBuildResult> {
    if (conversationKey.isBlank()) return emptyList()
    return postImportAnalysisMutex.withLock {
        // Keep the database lease short: never hold maintenance admission while
        // the local model is generating over a batch of imported messages.
        val linkedContactIds = DatabaseAccess.scope.withAccess {
            LocalDatabase.get(context).archiveDao()
                .linkedContactIdsForConversation(conversationKey)
        }
        val results = linkedContactIds.map { contactId ->
            val modelReady = runtime.state.value.ready
            LocalMemoryEngine.buildPersonMemoryFromArchive(
                contactId = contactId,
                pageSize = 250,
                now = System.currentTimeMillis(),
                generateModelResponse = if (!modelReady) null else { prompt ->
                    runtime.generateIsolated(prompt)
                },
                loadPage = { beforeTime, beforeId ->
                    DatabaseAccess.scope.withAccess {
                        LocalDatabase.get(context).archiveDao()
                            .incomingMessagesForContactAnalysisPage(
                                contactId, 250, beforeTime, beforeId
                            )
                    }
                },
                persistDraft = { draft, historyId ->
                    DatabaseAccess.scope.withAccess {
                        LocalDatabase.get(context).archiveDao()
                            .rememberObservedPersonInsightAutomatically(
                                draft.insight, draft.evidence, historyId
                            )
                    }
                },
                loadExistingInsights = {
                    DatabaseAccess.scope.withAccess {
                        LocalDatabase.get(context).archiveDao().activePersonInsights(contactId)
                    }
                },
                persistLongitudinalDraft = { draft, _ ->
                    DatabaseAccess.scope.withAccess {
                        LocalDatabase.get(context).archiveDao()
                            .rememberObservedPersonInsight(draft.insight, draft.evidence)
                    }
                }
            )
        }
        if (runtime.state.value.ready) {
            analyseRelationshipSuggestionsAfterImport(context, conversationKey, runtime)
        }
        results
    }
}

private suspend fun analyseRelationshipSuggestionsAfterImport(
    context: Context,
    conversationKey: String,
    runtime: LocalModelRuntimeAdapter
): Int {
    if (conversationKey.isBlank() || !runtime.state.value.ready) return 0
    val dao = { LocalDatabase.get(context).archiveDao() }
    // Use every explicitly linked sender mapping, not only participants from the just-imported chat.
    val linkedPeople = DatabaseAccess.scope.withAccess {
        dao().linkedParticipants()
    }.distinctBy { it.conversationKey to it.senderLabel }
    if (linkedPeople.map { it.contactId }.distinct().size < 2) return 0

    val globalCursorKey = "__phoenix_relationship_analysis_all__"
    var afterMessageId = DatabaseAccess.scope.withAccess {
        dao().relationshipAnalysisCursor(globalCursorKey) ?: 0L
    }
    var savedSuggestions = 0
    val pageSize = 96
    while (true) {
        val page = DatabaseAccess.scope.withAccess {
            dao().incomingLinkedMessagesForRelationshipAnalysis(afterMessageId, pageSize)
        }
        if (page.isEmpty()) break
        for (batch in page.chunked(12)) {
            val contextMessages = if (batch.first().id > 1L) {
                DatabaseAccess.scope.withAccess {
                    dao().relationshipAnalysisContextMessages(batch.first().id - 1L, 8)
                }.asReversed()
            } else emptyList()
            val promptMessages = (contextMessages + batch).distinctBy { it.id }
            val prompt = LocalRelationshipHypothesisAnalyzer.buildPrompt(promptMessages, linkedPeople)
            val response = try {
                runtime.generateIsolated(prompt)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep this page's cursor unchanged so a later import can retry it.
                return savedSuggestions
            }
            val candidates = LocalRelationshipHypothesisAnalyzer.parseCandidates(
                response, promptMessages, linkedPeople
            )
            for (candidate in candidates) {
                val suggestionId = UUID.randomUUID().toString()
                val evidence = candidate.evidence.mapNotNull { message ->
                    val author = linkedPeople.firstOrNull {
                        it.conversationKey == message.conversationKey && it.senderLabel == message.sender
                    } ?: return@mapNotNull null
                    RelationshipSuggestionEvidence(
                        suggestionId = suggestionId,
                        messageId = message.id,
                        conversationKey = message.conversationKey,
                        authorContactId = author.contactId,
                        senderLabel = message.sender,
                        observedAt = message.receivedAt
                    )
                }
                if (evidence.size < 2) continue
                val suggestion = RelationshipSuggestion(
                    suggestionId = suggestionId,
                    personAId = candidate.personAId,
                    personBId = candidate.personBId,
                    relationshipLabel = candidate.relationshipLabel,
                    rationale = candidate.rationale,
                    status = "pending",
                    createdAt = System.currentTimeMillis(),
                    reviewedAt = null
                )
                val saved = DatabaseAccess.scope.withAccess {
                    dao().savePendingRelationshipSuggestion(suggestion, evidence)
                }
                if (saved) savedSuggestions++
            }
        }
        afterMessageId = page.maxOf { it.id }
        val checkpointSaved = DatabaseAccess.scope.withAccess {
            dao().saveRelationshipAnalysisStateIfMappingsUnchanged(
                RelationshipAnalysisState(globalCursorKey, afterMessageId, System.currentTimeMillis()),
                linkedPeople
            )
        }
        // A sender link changed during inference. Leave the cursor untouched so the
        // corrected mapping can reprocess this page on the next import.
        if (!checkpointSaved) return savedSuggestions
        if (page.size < pageSize) break
    }
    reconcileExistingRelationshipSuggestions(runtime, linkedPeople, dao)
    savedSuggestions += analyseRelationshipPairsAcrossArchive(runtime, linkedPeople, dao)
    return savedSuggestions
}

/**
 * Incrementally backfills relationship discovery across the full linked archive.
 * Pair history samples the oldest and newest messages plus a rotating middle
 * window, reducing permanent blind spots in long conversations. Four pairs are
 * processed per import; identity-guarded cursors resume pair and window progress.
 */
/**
 * Resolve a lexicographically ordered pair by its linear cursor without
 * materialising the O(n²) pair list on memory-constrained Android devices.
 */
internal fun relationshipPairAt(personIds: List<String>, pairIndex: Long): Pair<String, String>? {
    val size = personIds.size.toLong()
    if (size < 2L || pairIndex < 0L || pairIndex >= size * (size - 1L) / 2L) return null

    fun pairsBefore(firstIndex: Long): Long =
        firstIndex * (2L * size - firstIndex - 1L) / 2L

    var low = 0L
    var high = size - 2L
    while (low < high) {
        val middle = (low + high + 1L) / 2L
        if (pairsBefore(middle) <= pairIndex) low = middle else high = middle - 1L
    }
    val secondIndex = low + 1L + (pairIndex - pairsBefore(low))
    if (secondIndex >= size) return null
    return personIds[low.toInt()] to personIds[secondIndex.toInt()]
}

private suspend fun analyseRelationshipPairsAcrossArchive(
    runtime: LocalModelRuntimeAdapter,
    linkedPeople: List<app.socialos.data.LinkedParticipant>,
    dao: () -> app.socialos.data.ArchiveDao
): Int {
    val personIds = linkedPeople.map { it.contactId }.distinct().sorted()
    if (!runtime.state.value.ready || personIds.size < 2) return 0
    val pairCount = personIds.size.toLong() * (personIds.size.toLong() - 1L) / 2L
    val cursorKey = "__phoenix_relationship_pair_scan_all__"
    val windowCursorKey = "__phoenix_relationship_pair_window_all__"
    var pairIndex = DatabaseAccess.scope.withAccess {
        (dao().relationshipAnalysisCursor(cursorKey) ?: 0L).coerceAtLeast(0L)
    }
    val rollingWindowOffset = DatabaseAccess.scope.withAccess {
        dao().relationshipAnalysisCursor(windowCursorKey) ?: 0L
    }.coerceAtLeast(0L)
    // Cycle back to the first pair after a complete pass. This ensures pairs
    // checked before a later import are eventually revisited with newer messages.
    if (pairIndex >= pairCount) pairIndex = 0L
    var saved = 0
    val endIndex = minOf(pairIndex + 4L, pairCount)
    while (pairIndex < endIndex) {
        val (personAId, personBId) = relationshipPairAt(personIds, pairIndex) ?: return saved
        val contactIds = listOf(personAId, personBId)
        val messageCount = DatabaseAccess.scope.withAccess {
            dao().countRelationshipMessagesForPeople(contactIds)
        }
        val maximumWindowOffset = (messageCount - 8).coerceAtLeast(0)
        val middleOffset = if (maximumWindowOffset == 0) 0 else
            (rollingWindowOffset % (maximumWindowOffset.toLong() + 1L)).toInt()
        val oldest = DatabaseAccess.scope.withAccess {
            dao().oldestRelationshipMessagesForPeople(contactIds, 4)
        }
        val middle = DatabaseAccess.scope.withAccess {
            dao().relationshipMessageWindowForPeople(contactIds, 8, middleOffset)
        }
        val newest = DatabaseAccess.scope.withAccess {
            dao().recentRelationshipMessagesForPeople(contactIds, 8)
        }.asReversed()
        val messages = (oldest + middle + newest).distinctBy { it.id }
            .sortedWith(compareBy<app.socialos.data.SocialMessage> { it.receivedAt }.thenBy { it.id })
            .take(20)
        if (messages.size >= 2) {
            val pairMappings = linkedPeople.filter { it.contactId == personAId || it.contactId == personBId }
            val prompt = LocalRelationshipHypothesisAnalyzer.buildPrompt(messages, pairMappings)
            val response = try {
                runtime.generateIsolated(prompt)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Do not advance this pair; the next import can retry it.
                return saved
            }
            val candidate = LocalRelationshipHypothesisAnalyzer.parseCandidates(
                response, messages, pairMappings
            ).firstOrNull {
                it.personAId == personAId && it.personBId == personBId ||
                    it.personAId == personBId && it.personBId == personAId
            }
            if (candidate != null) {
                val suggestionId = UUID.randomUUID().toString()
                val evidence = candidate.evidence.mapNotNull { message ->
                    val author = pairMappings.firstOrNull {
                        it.conversationKey == message.conversationKey && it.senderLabel == message.sender
                    } ?: return@mapNotNull null
                    RelationshipSuggestionEvidence(
                        suggestionId = suggestionId,
                        messageId = message.id,
                        conversationKey = message.conversationKey,
                        authorContactId = author.contactId,
                        senderLabel = message.sender,
                        observedAt = message.receivedAt
                    )
                }
                if (evidence.size >= 2) {
                    val suggestion = RelationshipSuggestion(
                        suggestionId = suggestionId,
                        personAId = candidate.personAId,
                        personBId = candidate.personBId,
                        relationshipLabel = candidate.relationshipLabel,
                        rationale = candidate.rationale,
                        status = "pending",
                        createdAt = System.currentTimeMillis(),
                        reviewedAt = null
                    )
                    if (DatabaseAccess.scope.withAccess {
                            dao().savePendingRelationshipSuggestion(suggestion, evidence)
                        }
                    ) saved++
                }
            }
        }
        pairIndex++
        val checkpointSaved = DatabaseAccess.scope.withAccess {
            dao().saveRelationshipAnalysisStateIfMappingsUnchanged(
                RelationshipAnalysisState(cursorKey, pairIndex, System.currentTimeMillis()),
                linkedPeople
            )
        }
        if (!checkpointSaved) return saved
    }
    val windowCheckpointSaved = DatabaseAccess.scope.withAccess {
        dao().saveRelationshipAnalysisStateIfMappingsUnchanged(
            RelationshipAnalysisState(
                windowCursorKey,
                rollingWindowOffset + 8L,
                System.currentTimeMillis()
            ),
            linkedPeople
        )
    }
    if (!windowCheckpointSaved) return saved
    return saved
}

private suspend fun reconcileExistingRelationshipSuggestions(
    runtime: LocalModelRuntimeAdapter,
    linkedPeople: List<app.socialos.data.LinkedParticipant>,
    dao: () -> app.socialos.data.ArchiveDao
) {
    if (!runtime.state.value.ready || linkedPeople.map { it.contactId }.distinct().size < 2) return
    val totalQueued = DatabaseAccess.scope.withAccess {
        dao().countRelationshipSuggestionsForReconciliation()
    }
    if (totalQueued <= 0) return

    // Round-robin through the bounded queue. The cursor advances even when a
    // particular model response is malformed or inference fails, so one bad
    // suggestion cannot monopolise every import. Unlike changing createdAt,
    // this leaves the user's review ordering and original creation time intact.
    val cursorKey = "__phoenix_relationship_reconciliation_all__"
    val startOffset = DatabaseAccess.scope.withAccess {
        dao().relationshipAnalysisCursor(cursorKey) ?: 0L
    }.coerceAtLeast(0L) % totalQueued.toLong()
    val batchSize = minOf(8, totalQueued)
    val firstPageSize = minOf(batchSize, totalQueued - startOffset.toInt())
    val firstPage = DatabaseAccess.scope.withAccess {
        dao().relationshipSuggestionsForReconciliation(firstPageSize, startOffset.toInt())
    }
    val remaining = batchSize - firstPage.size
    val wrappedPage = if (remaining > 0) {
        DatabaseAccess.scope.withAccess {
            dao().relationshipSuggestionsForReconciliation(remaining, 0)
        }
    } else emptyList()
    val existingSuggestions = firstPage + wrappedPage

    for (existing in existingSuggestions) {
        val originalEvidence = DatabaseAccess.scope.withAccess {
            dao().relationshipSuggestionEvidenceMessages(existing.suggestionId)
        }
        val recentMessages = DatabaseAccess.scope.withAccess {
            dao().recentRelationshipMessagesForPeople(
                listOf(existing.personAId, existing.personBId),
                limit = 12
            )
        }.asReversed()
        val messages = (originalEvidence.take(8) + recentMessages)
            .distinctBy { it.id }
            .sortedWith(compareBy<app.socialos.data.SocialMessage> { it.receivedAt }.thenBy { it.id })
            .takeLast(20)
        if (messages.size < 2) continue

        val pairMappings = linkedPeople.filter {
            it.contactId == existing.personAId || it.contactId == existing.personBId
        }
        if (pairMappings.map { it.contactId }.distinct().size != 2) continue
        val prompt = LocalRelationshipHypothesisAnalyzer.buildReconciliationPrompt(
            existing, messages, pairMappings
        )
        val response = try {
            runtime.generateIsolated(prompt)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            continue
        }
        if (response.trim().equals("NONE", ignoreCase = true)) {
            DatabaseAccess.scope.withAccess {
                dao().withdrawContradictedRelationshipSuggestion(
                    existing.suggestionId, System.currentTimeMillis(), linkedPeople
                )
            }
            continue
        }
        val updated = LocalRelationshipHypothesisAnalyzer.parseCandidates(
            response, messages, pairMappings
        ).firstOrNull {
            it.personAId == existing.personAId && it.personBId == existing.personBId ||
                it.personAId == existing.personBId && it.personBId == existing.personAId
        } ?: continue
        val suggestionId = existing.suggestionId
        val evidence = updated.evidence.mapNotNull { message ->
            val author = pairMappings.firstOrNull {
                it.conversationKey == message.conversationKey && it.senderLabel == message.sender
            } ?: return@mapNotNull null
            RelationshipSuggestionEvidence(
                suggestionId = suggestionId,
                messageId = message.id,
                conversationKey = message.conversationKey,
                authorContactId = author.contactId,
                senderLabel = message.sender,
                observedAt = message.receivedAt
            )
        }
        if (evidence.size < 2) continue
        DatabaseAccess.scope.withAccess {
            dao().reconcileRelationshipSuggestion(
                suggestionId = suggestionId,
                label = updated.relationshipLabel,
                rationale = ("Updated after checking newer archive messages: " + updated.rationale).take(220),
                evidence = evidence,
                reviewedAt = System.currentTimeMillis(),
                expectedMappings = linkedPeople
            )
        }
    }

    val nextOffset = (startOffset + existingSuggestions.size.toLong()) % totalQueued.toLong()
    DatabaseAccess.scope.withAccess {
        dao().saveRelationshipAnalysisStateIfMappingsUnchanged(
            RelationshipAnalysisState(cursorKey, nextOffset, System.currentTimeMillis()),
            linkedPeople
        )
    }
}

