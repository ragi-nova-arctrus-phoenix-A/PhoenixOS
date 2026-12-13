package app.socialos.intelligence

import app.socialos.data.ArchiveDao
import app.socialos.data.ConversationMemoryTerm
import app.socialos.data.ConversationMemoryMessageTerms
import app.socialos.data.MessageDao
import java.util.Locale

/** Progress from one resumable indexing pass over a conversation's complete imported history. */
data class ConversationMemoryIndexResult(
    val processedThisRun: Int,
    val totalIndexed: Int,
    val lastIndexedMessageId: Long,
    val topicSignals: List<ConversationMemoryTerm>
)

/**
 * Extractive, local-only archive index. It processes every imported message in bounded
 * batches and records exact message provenance for each keyword signal. These signals
 * are retrieval hints, not semantic summaries or claims about a participant.
 */
object ConversationMemoryIndexer {
    private const val BATCH_SIZE = 64
    private const val TERMS_PER_MESSAGE = 8
    private val tokenPattern = Regex("[\\p{L}\\p{N}]{3,}")
    private val stopWords = setOf(
        "the", "and", "for", "that", "this", "with", "you", "your", "are", "was",
        "were", "have", "has", "had", "but", "not", "what", "when", "where", "how",
        "why", "who", "from", "they", "them", "then", "there", "their", "about",
        "just", "like", "okay", "yeah", "yes", "hey", "hello", "will", "would",
        "could", "should", "can", "did", "hai", "hain", "tha", "thi", "the", "aur",
        "hai", "ho", "ki", "ka", "ke", "ko", "me", "mein", "mai", "kya", "kaise",
        "kab", "kyun", "nahi", "nahin", "haan", "han", "tum", "aap", "hum", "mera",
        "meri", "mere", "tera", "teri", "tere", "yeh", "woh", "toh", "bhi", "ab", "liye", "karte", "karti", "karta", "karna", "karne",
        "kal", "bas", "kar", "karo", "raha", "rahi", "rahe"
    )

    suspend fun indexConversation(
        messageDao: MessageDao,
        archiveDao: ArchiveDao,
        conversationKey: String,
        onProgress: (suspend (processedThisRun: Int) -> Unit)? = null
    ): ConversationMemoryIndexResult {
        require(conversationKey.isNotBlank())
        var cursor = archiveDao.conversationMemoryIndex(conversationKey)?.lastIndexedMessageId ?: 0L
        var processed = 0
        while (true) {
            val batch = messageDao.messagesAfterIdForIndexing(conversationKey, cursor, BATCH_SIZE)
            if (batch.isEmpty()) break
            val batchTerms = batch.map { message ->
                ConversationMemoryMessageTerms(
                    messageId = message.id,
                    observedAt = message.receivedAt,
                    terms = extractTerms(message.body)
                )
            }
            archiveDao.recordConversationMemoryBatch(conversationKey, batchTerms)
            cursor = batch.last().id
            processed += batch.size
            onProgress?.invoke(processed)
            if (batch.size < BATCH_SIZE) break
        }
        val index = archiveDao.conversationMemoryIndex(conversationKey)
        return ConversationMemoryIndexResult(
            processedThisRun = processed,
            totalIndexed = index?.indexedMessageCount ?: 0,
            lastIndexedMessageId = index?.lastIndexedMessageId ?: 0L,
            topicSignals = archiveDao.conversationMemoryTerms(conversationKey, 12)
        )
    }

    internal fun extractTerms(body: String): List<String> =
        tokenPattern.findAll(body.lowercase(Locale.ROOT))
            .map { it.value }
            .filterNot { it in stopWords || it.all(Char::isDigit) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(TERMS_PER_MESSAGE)
            .map { it.key }
}
