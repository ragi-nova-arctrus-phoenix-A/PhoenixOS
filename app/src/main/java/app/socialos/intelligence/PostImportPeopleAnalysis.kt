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
        linkedContactIds.map { contactId ->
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
    val linkedPeople = DatabaseAccess.scope.withAccess {
        dao().linkedParticipants().filter { it.conversationKey == conversationKey }
    }.distinctBy { it.senderLabel }
    if (linkedPeople.map { it.contactId }.distinct().size < 2) return 0

    var afterMessageId = DatabaseAccess.scope.withAccess {
        dao().relationshipAnalysisCursor(conversationKey) ?: 0L
    }
    var savedSuggestions = 0
    val pageSize = 96
    while (true) {
        val page = DatabaseAccess.scope.withAccess {
            dao().incomingLinkedMessagesForRelationshipAnalysis(conversationKey, afterMessageId, pageSize)
        }
        if (page.isEmpty()) break
        for (batch in page.chunked(12)) {
            val contextMessages = if (batch.first().id > 1L) {
                DatabaseAccess.scope.withAccess {
                    dao().relationshipAnalysisContextMessages(conversationKey, batch.first().id - 1L, 8)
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
                    val author = linkedPeople.firstOrNull { it.senderLabel == message.sender } ?: return@mapNotNull null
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
        DatabaseAccess.scope.withAccess {
            dao().saveRelationshipAnalysisState(
                RelationshipAnalysisState(conversationKey, afterMessageId, System.currentTimeMillis())
            )
        }
        if (page.size < pageSize) break
    }
    return savedSuggestions
}
