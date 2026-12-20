package app.socialos.intelligence

import android.content.Context
import app.socialos.data.ConversationMemoryWork
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Durable orchestration for deterministic conversation indexing.
 *
 * Queue rows contain only a conversation key and retry metadata. Message content remains
 * in the encrypted archive and is read by ConversationMemoryIndexer in bounded batches.
 * Failed or interrupted work remains queued for a later startup/import retry.
 */
object ConversationMemoryWorkQueue {
    private const val MAX_ITEMS_PER_DRAIN = 2
    private const val MAX_STARTUP_RECONCILE = 2
    private val drainMutex = Mutex()

    /**
     * Recovers the narrow crash window between a successful archive commit and enqueue.
     * Only conversations whose persisted indexing cursor trails their newest message are
     * selected, and the startup scan is deliberately capped to keep low-RAM launches bounded.
     */
    suspend fun reconcileAndDrain(context: Context) {
        val appContext = context.applicationContext
        val keys = DatabaseAccess.scope.withAccess {
            LocalDatabase.get(appContext).archiveDao()
                .conversationsNeedingMemoryIndex(MAX_STARTUP_RECONCILE)
        }
        enqueueAndDrain(appContext, keys)
    }

    suspend fun enqueueAndDrain(context: Context, conversationKeys: Collection<String>) {
        val keys = conversationKeys.asSequence()
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
        if (keys.isNotEmpty()) {
            val now = System.currentTimeMillis()
            DatabaseAccess.scope.withAccess {
                val dao = LocalDatabase.get(context.applicationContext).archiveDao()
                keys.forEach { key ->
                    dao.enqueueConversationMemoryWork(
                        ConversationMemoryWork(conversationKey = key, enqueuedAt = now)
                    )
                }
            }
        }
        drain(context)
        PersonInsightAnalysisWorkQueue.reconcileAndDrain(context.applicationContext)
    }

    /** Processes one bounded snapshot; newly enqueued and failed items wait for a later drain. */
    suspend fun drain(context: Context) = drainMutex.withLock {
        val appContext = context.applicationContext
        val pending = DatabaseAccess.scope.withAccess {
            LocalDatabase.get(appContext).archiveDao()
                .pendingConversationMemoryWork(MAX_ITEMS_PER_DRAIN, System.currentTimeMillis())
        }
        pending.forEach { work ->
            try {
                ConversationMemoryIndexer.indexConversation(appContext, work.conversationKey)
                PersonInsightAnalysisWorkQueue.enqueueConversation(appContext, work.conversationKey)
                DatabaseAccess.scope.withAccess {
                    LocalDatabase.get(appContext).archiveDao()
                        .completeConversationMemoryWork(work.conversationKey)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Never persist exception text: it may contain local paths or imported-data details.
                DatabaseAccess.scope.withAccess {
                    LocalDatabase.get(appContext).archiveDao()
                        .recordConversationMemoryWorkFailure(work.conversationKey, System.currentTimeMillis())
                }
            }
        }
    }
}
