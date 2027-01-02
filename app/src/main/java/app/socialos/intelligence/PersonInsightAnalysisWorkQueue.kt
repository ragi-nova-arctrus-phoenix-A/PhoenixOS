package app.socialos.intelligence

import android.content.Context
import app.socialos.data.PersonInsightAnalysisWork
import app.socialos.data.PersonModelInsightWork
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Autonomous deterministic People-card maintenance.
 *
 * The durable queue stores only a contact ID, a message-ID cursor and retry metadata.
 * It never copies message text. Analysis reads the encrypted archive in bounded keyset
 * pages and persists only source-backed observations accepted by the existing DAO policy.
 */
internal fun hasUnanalysedIncomingMessages(lastAnalyzedMessageId: Long, newestIncomingMessageId: Long): Boolean =
    newestIncomingMessageId > lastAnalyzedMessageId

internal fun personModelInsightPromptMessages(
    precedingMessagesNewestFirst: List<app.socialos.data.SocialMessage>,
    pageMessages: List<app.socialos.data.SocialMessage>
): List<app.socialos.data.SocialMessage> {
    val pageIds = pageMessages.mapTo(HashSet()) { it.id }
    return (
        precedingMessagesNewestFirst.asReversed().takeLast(16).filterNot { it.id in pageIds } +
            pageMessages
        ).distinctBy { it.id }.sortedBy { it.id }
}


/**
 * Select a bounded, relevance-ranked and diversity-aware set of active memories.
 *
 * The reranking step adapts the Maximal Marginal Relevance (MMR) idea used by
 * Llamatik's local RAG vector retrieval, replacing vector cosine similarity with
 * token-set cosine/Jaccard similarity so this path stays dependency-free and works
 * with the current lexical People-memory representation.
 *
 * Confirmed user facts remain a higher-priority tier than machine observations.
 * Within each tier, relevant memories are balanced against redundancy; original DAO
 * order is the final tie-breaker to keep results deterministic.
 */
internal fun selectRelevantPersonMemories(
    candidates: List<app.socialos.data.PersonInsightPromptContext>,
    pageMessages: List<app.socialos.data.SocialMessage>,
    limit: Int = 6
): List<app.socialos.data.PersonInsightPromptContext> {
    require(limit >= 0)
    if (limit == 0 || candidates.isEmpty()) return emptyList()

    val ignored = setOf(
        "the", "and", "for", "with", "that", "this", "from", "they", "them", "their",
        "about", "have", "has", "had", "you", "your", "are", "was", "were", "will",
        "would", "could", "should", "into", "when", "what", "where", "which", "while",
        "been", "being", "also", "very", "just", "more", "some", "than", "then",
        "there", "here"
    )
    val tokenizer = Regex("[\\p{L}\\p{N}]{3,}")
    fun terms(value: String): Set<String> = tokenizer.findAll(value.lowercase(java.util.Locale.ROOT))
        .map { it.value }
        .filterNot { it in ignored }
        .toSet()

    val pageTerms = pageMessages.asSequence().flatMap { terms(it.body).asSequence() }.toSet()
    if (pageTerms.isEmpty()) return candidates.take(limit)

    data class Candidate(
        val index: Int,
        val memory: app.socialos.data.PersonInsightPromptContext,
        val confirmed: Boolean,
        val terms: Set<String>,
        val relevance: Double
    )

    fun cosine(left: Set<String>, right: Set<String>): Double {
        if (left.isEmpty() || right.isEmpty()) return 0.0
        val overlap = left.count { it in right }.toDouble()
        return overlap / kotlin.math.sqrt(left.size.toDouble() * right.size.toDouble())
    }

    fun jaccard(left: Set<String>, right: Set<String>): Double {
        if (left.isEmpty() || right.isEmpty()) return 0.0
        val intersection = left.count { it in right }
        val union = left.size + right.size - intersection
        return if (union == 0) 0.0 else intersection.toDouble() / union.toDouble()
    }

    val remaining = candidates.mapIndexed { index, memory ->
        val memoryTerms = terms(memory.statement + " " + memory.category)
        Candidate(
            index = index,
            memory = memory,
            confirmed = memory.origin == "user_confirmed",
            terms = memoryTerms,
            relevance = cosine(pageTerms, memoryTerms)
        )
    }.toMutableList()

    val selected = mutableListOf<Candidate>()
    val relevanceWeight = 0.8
    while (selected.size < limit && remaining.isNotEmpty()) {
        var bestIndex = 0
        var bestScore = Double.NEGATIVE_INFINITY
        var bestRelevance = Double.NEGATIVE_INFINITY
        var bestConfirmed = false

        remaining.forEachIndexed { index, candidate ->
            val redundancy = selected.maxOfOrNull { chosen -> jaccard(candidate.terms, chosen.terms) } ?: 0.0
            val score = relevanceWeight * candidate.relevance - (1.0 - relevanceWeight) * redundancy
            val isBetter = candidate.confirmed && !bestConfirmed ||
                candidate.confirmed == bestConfirmed && (
                    score > bestScore ||
                        score == bestScore && (
                            candidate.relevance > bestRelevance ||
                                candidate.relevance == bestRelevance && candidate.index < remaining[bestIndex].index
                            )
                    )
            if (isBetter) {
                bestIndex = index
                bestScore = score
                bestRelevance = candidate.relevance
                bestConfirmed = candidate.confirmed
            }
        }
        selected += remaining.removeAt(bestIndex)
    }
    return selected.map { it.memory }
}

internal fun nextPersonModelInsightCursor(
    currentCursor: Long,
    processedMessageIds: Collection<Long>,
    newestKnownMessageId: Long
): Long = maxOf(currentCursor, processedMessageIds.maxOrNull() ?: newestKnownMessageId)

/**
 * Model-backed People analysis is separately persisted from deterministic analysis.
 * It processes every linked incoming message in small cursor-based batches while an
 * already-loaded local model is available. No prompts or message bodies enter the work table.
 */
object PersonModelInsightAnalysisQueue {
    private const val MAX_CONTACTS_PER_DRAIN = 1
    private const val MAX_CONTACTS_PER_RECONCILE = 256
    private const val MODEL_BATCH_SIZE = 8
    private val drainMutex = Mutex()

    suspend fun enqueueContacts(context: Context, contactIds: Collection<String>) {
        if (contactIds.isEmpty()) return
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()
        DatabaseAccess.scope.withAccess {
            val dao = LocalDatabase.get(appContext).archiveDao()
            contactIds.filter(String::isNotBlank).distinct().forEach { contactId ->
                // INSERT OR IGNORE preserves an existing cursor, retry window and queue position.
                // New messages remain discoverable because pending work compares the cursor with MAX(message.id).
                dao.insertPersonModelInsightWork(PersonModelInsightWork(contactId, now))
            }
        }
    }

    /** Recover missed import/link events without scanning or loading any model. */
    suspend fun reconcile(context: Context) {
        val appContext = context.applicationContext
        val ids = DatabaseAccess.scope.withAccess {
            LocalDatabase.get(appContext).archiveDao().contactsNeedingPersonModelInsightAnalysis(MAX_CONTACTS_PER_RECONCILE)
        }
        enqueueContacts(appContext, ids)
    }

    /** Process one bounded page for one person only when the existing model is ready. */
    suspend fun drain(context: Context, runtime: LocalModelRuntimeAdapter) = drainMutex.withLock {
        if (!runtime.state.value.ready) return@withLock
        val appContext = context.applicationContext
        val pending = DatabaseAccess.scope.withAccess {
            LocalDatabase.get(appContext).archiveDao()
                .pendingPersonModelInsightWork(MAX_CONTACTS_PER_DRAIN, System.currentTimeMillis())
        }
        pending.forEach { work ->
            try {
                analyseContact(appContext, work.contactId, work.lastAnalyzedMessageId, runtime)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                DatabaseAccess.scope.withAccess {
                    LocalDatabase.get(appContext).archiveDao()
                        .recordPersonModelInsightFailure(work.contactId, System.currentTimeMillis())
                }
            }
        }
    }

    private suspend fun analyseContact(
        context: Context,
        contactId: String,
        lastAnalyzedMessageId: Long,
        runtime: LocalModelRuntimeAdapter
    ) {
        val dao = DatabaseAccess.scope.withAccess { LocalDatabase.get(context).archiveDao() }
        val total = DatabaseAccess.scope.withAccess { dao.countIncomingMessagesForContactAnalysis(contactId) }
        val newestId = DatabaseAccess.scope.withAccess { dao.latestIncomingMessageIdForPersonAnalysis(contactId) }
        if (total < 3 || newestId <= lastAnalyzedMessageId) {
            DatabaseAccess.scope.withAccess {
                dao.completePersonModelInsightWork(
                    contactId,
                    nextPersonModelInsightCursor(lastAnalyzedMessageId, emptyList(), newestId),
                    System.currentTimeMillis()
                )
            }
            return
        }

        val page = DatabaseAccess.scope.withAccess {
            dao.incomingMessagesForContactAnalysisAfterId(contactId, lastAnalyzedMessageId, MODEL_BATCH_SIZE)
        }
        if (page.isEmpty()) {
            DatabaseAccess.scope.withAccess {
                dao.completePersonModelInsightWork(
                    contactId,
                    nextPersonModelInsightCursor(lastAnalyzedMessageId, emptyList(), newestId),
                    System.currentTimeMillis()
                )
            }
            return
        }
        if (!runtime.state.value.ready) return

        // Keep a bounded rolling evidence window: up to 16 preceding linked messages
        // plus this page's 8 new messages. The overlap lets adjacent inferences retain
        // local continuity without claiming whole-archive reasoning. The durable cursor
        // still advances only through the newly processed page.
        val earlier = DatabaseAccess.scope.withAccess {
            dao.incomingMessagesForContactAnalysisBeforeId(contactId, page.first().id, 16)
        }
        val promptMessages = personModelInsightPromptMessages(earlier, page)
        if (promptMessages.size < 3) {
            DatabaseAccess.scope.withAccess {
                dao.completePersonModelInsightWork(
                    contactId,
                    nextPersonModelInsightCursor(lastAnalyzedMessageId, page.map { it.id }, newestId),
                    System.currentTimeMillis()
                )
            }
            return
        }

        val person = DatabaseAccess.scope.withAccess {
            LocalDatabase.get(context).archiveDao().contactById(contactId)
        } ?: return
        val (existingFacts, memoryCandidates) = DatabaseAccess.scope.withAccess {
            dao.personInsightsForLongitudinalReconciliation(contactId) to dao.promptInsightsForContact(contactId)
        }
        val promptMemories = selectRelevantPersonMemories(memoryCandidates, promptMessages)
        val response = runtime.generateIsolated(
            LocalModelPromptBuilder.buildPersonMemoryPrompt(person.displayName, promptMessages, promptMemories)
        )
        val now = System.currentTimeMillis()
        val extractedDrafts = LocalPersonInsightAnalyzer.parseModelObservations(contactId, promptMessages, response, now)
        val drafts = LongitudinalPersonInsightPolicy.reconcile(extractedDrafts, existingFacts).map { it.draft }
        DatabaseAccess.scope.withAccess {
            val archive = LocalDatabase.get(context).archiveDao()
            drafts.forEach { draft ->
                archive.rememberObservedPersonInsight(
                    draft.insight.copy(status = "active", origin = "observed"),
                    draft.evidence
                )
            }
            val processedCursor = nextPersonModelInsightCursor(
                lastAnalyzedMessageId,
                page.map { it.id },
                newestId
            )
            // Cursor advances only after the batch's evidence-backed observations are saved.
            // The DAO also rotates enqueue time so other people get a fair turn next.
            archive.completePersonModelInsightWork(contactId, processedCursor, now)
        }
    }
}

object PersonInsightAnalysisWorkQueue {
    private const val MAX_CONTACTS_PER_DRAIN = 1
    private const val MESSAGE_PAGE_SIZE = 250
    private const val MAX_STARTUP_RECONCILE = 1
    private val drainMutex = Mutex()

    /** Queue the people linked to a conversation after its archive indexing/import succeeds. */
    suspend fun enqueueConversation(context: Context, conversationKey: String) {
        if (conversationKey.isBlank()) return
        val appContext = context.applicationContext
        ParticipantIdentityOrganizer.organizeConversation(appContext, conversationKey)
        val contactIds = DatabaseAccess.scope.withAccess {
            LocalDatabase.get(appContext).archiveDao()
                .linkedContactsWithIncomingMessages(conversationKey)
        }
        enqueueContacts(appContext, contactIds)
    }

    /** Reanalyse a person after an explicit identity-link change, including older newly linked history. */
    suspend fun enqueueContactAndDrain(context: Context, contactId: String) {
        if (contactId.isBlank()) return
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()
        DatabaseAccess.scope.withAccess {
            val dao = LocalDatabase.get(appContext).archiveDao()
            dao.insertPersonInsightAnalysisWork(
                PersonInsightAnalysisWork(contactId = contactId, enqueuedAt = now)
            )
            dao.invalidatePersonInsightAnalysisCursor(contactId, now)
            dao.invalidatePersonModelInsightCursor(contactId, now)
        }
        PersonModelInsightAnalysisQueue.enqueueContacts(appContext, listOf(contactId))
        drain(appContext)
    }

    /**
     * Recover missed enqueue events and resume one contact per drain.
     * This intentionally keeps startup/import work small on 4 GB devices.
     */
    suspend fun reconcileAndDrain(context: Context) {
        val appContext = context.applicationContext
        val contactIds = DatabaseAccess.scope.withAccess {
            LocalDatabase.get(appContext).archiveDao()
                .contactsNeedingPersonInsightAnalysis(MAX_STARTUP_RECONCILE)
        }
        enqueueContacts(appContext, contactIds)
        drain(appContext)
    }

    private suspend fun enqueueContacts(context: Context, contactIds: Collection<String>) {
        if (contactIds.isEmpty()) return
        val now = System.currentTimeMillis()
        DatabaseAccess.scope.withAccess {
            val dao = LocalDatabase.get(context.applicationContext).archiveDao()
            contactIds.filter(String::isNotBlank).distinct().forEach { contactId ->
                dao.insertPersonInsightAnalysisWork(
                    PersonInsightAnalysisWork(contactId = contactId, enqueuedAt = now)
                )
                // Refresh priority without resetting the last successfully analysed cursor.
                dao.refreshPersonInsightAnalysisEnqueueTime(contactId, now)
            }
        }
        PersonModelInsightAnalysisQueue.enqueueContacts(context.applicationContext, contactIds)
    }

    /** Process one durable item; failures remain queued for a later retry. */
    suspend fun drain(context: Context) = drainMutex.withLock {
        val appContext = context.applicationContext
        val pending = DatabaseAccess.scope.withAccess {
            LocalDatabase.get(appContext).archiveDao()
                .pendingPersonInsightAnalysisWork(MAX_CONTACTS_PER_DRAIN, System.currentTimeMillis())
        }
        pending.forEach { work ->
            try {
                withContext(Dispatchers.IO) {
                    analyseContact(appContext, work.contactId, work.lastAnalyzedMessageId)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Do not persist exception text: it can contain local paths or imported content.
                DatabaseAccess.scope.withAccess {
                    LocalDatabase.get(appContext).archiveDao()
                        .recordPersonInsightAnalysisFailure(work.contactId, System.currentTimeMillis())
                }
            }
        }
    }

    private suspend fun analyseContact(context: Context, contactId: String, previousCursor: Long) {
        val now = System.currentTimeMillis()
        val archive = DatabaseAccess.scope.withAccess {
            LocalDatabase.get(context).archiveDao()
        }
        val newestMessageId = DatabaseAccess.scope.withAccess {
            archive.latestIncomingMessageIdForPersonAnalysis(contactId)
        }
        if (!hasUnanalysedIncomingMessages(previousCursor, newestMessageId)) return

        val accumulator = LocalPersonInsightAnalyzer.newAccumulator(contactId, now)
        var beforeReceivedAt: Long? = null
        var beforeMessageId: Long? = null
        while (true) {
            val page = DatabaseAccess.scope.withAccess {
                archive.incomingMessagesForContactAnalysisPage(
                    contactId, MESSAGE_PAGE_SIZE, beforeReceivedAt, beforeMessageId
                )
            }
            if (page.isEmpty()) break
            accumulator.addPage(page)
            page.lastOrNull()?.let { oldest ->
                beforeReceivedAt = oldest.receivedAt
                beforeMessageId = oldest.id
            }
            kotlinx.coroutines.yield()
        }

        val drafts = accumulator.finish()
        DatabaseAccess.scope.withAccess {
            val dao = LocalDatabase.get(context).archiveDao()
            drafts.forEach { draft ->
                // Reuse the same evidence and user-correction protection as the People screen.
                dao.rememberObservedPersonInsight(
                    draft.insight.copy(status = "active", origin = "observed"),
                    draft.evidence
                )
            }
            // Advance only after all proposals/observations have been committed.
            dao.completePersonInsightAnalysisWork(contactId, newestMessageId, System.currentTimeMillis())
        }
    }
}
