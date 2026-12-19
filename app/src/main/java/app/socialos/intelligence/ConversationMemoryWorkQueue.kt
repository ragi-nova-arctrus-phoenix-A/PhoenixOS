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
    private const val MAX_ITEMS_PER_DRAIN = 32
    private val drainMutex = Mutex()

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
    }

    /** Processes one bounded snapshot; newly enqueued and failed items wait for a later drain. */
    suspend fun drain(context: Context) = drainMutex.withLock {
        val appContext = context.applicationContext
        val pending = DatabaseAccess.scope.withAccess {
            LocalDatabase.get(appContext).archiveDao()
                .pendingConversationMemoryWork(MAX_ITEMS_PER_DRAIN)
        }
        pending.forEach { work ->
            try {
                ConversationMemoryIndexer.indexConversation(appContext, work.conversationKey)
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
