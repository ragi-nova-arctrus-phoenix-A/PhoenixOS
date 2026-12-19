package app.socialos.intelligence

import android.content.Context
import app.socialos.data.PersonInsightAnalysisWork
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

object PersonInsightAnalysisWorkQueue {
    private const val MAX_CONTACTS_PER_DRAIN = 1
    private const val MESSAGE_PAGE_SIZE = 250
    private const val MAX_STARTUP_RECONCILE = 1
    private val drainMutex = Mutex()

    /** Queue the people linked to a conversation after its archive indexing/import succeeds. */
    suspend fun enqueueConversation(context: Context, conversationKey: String) {
        if (conversationKey.isBlank()) return
        val appContext = context.applicationContext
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
        }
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
    }

    /** Process one durable item; failures remain queued for a later retry. */
    suspend fun drain(context: Context) = drainMutex.withLock {
        val appContext = context.applicationContext
        val pending = DatabaseAccess.scope.withAccess {
            LocalDatabase.get(appContext).archiveDao()
                .pendingPersonInsightAnalysisWork(MAX_CONTACTS_PER_DRAIN)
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
