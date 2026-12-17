package app.socialos.intelligence

import android.content.Context
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import app.socialos.data.ArchiveDao
import app.socialos.data.ConversationMemoryTerm
import app.socialos.data.ConversationMemoryMessageTerms
import app.socialos.data.ConversationMemoryMessageSignals
import app.socialos.data.MessageDao
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Progress from one resumable indexing pass over a conversation's complete imported history. */
data class ConversationMemoryIndexResult(
    val processedThisRun: Int,
    val totalIndexed: Int,
    val lastIndexedMessageId: Long,
    val topicSignals: List<ConversationMemoryTerm>
)

enum class ConversationMemoryIndexStage { KEYWORDS, SIGNALS }

data class ConversationMemoryIndexProgress(
    val stage: ConversationMemoryIndexStage,
    val processedMessages: Int
)

/**
 * Extractive, local-only archive index. It processes every imported message in bounded
 * batches and records exact message provenance for each keyword signal. These signals
 * are retrieval hints, not semantic summaries or claims about a participant.
 */
object ConversationMemoryIndexer {
    private const val BATCH_SIZE = 64
    private const val TERMS_PER_MESSAGE = 8
    private const val MAX_MESSAGE_CHARS_FOR_INDEXING = 20_000
    private const val MAX_QUERY_CHARS_FOR_EXPANSION = 4_000
    private const val MAX_TOKEN_CHARS = 64
    private val tokenPattern = Regex("[\\p{L}\\p{M}\\p{N}]{3,}")
    private val querySynonymGroups = listOf(
        setOf("trip", "travel", "journey", "safar", "यात्रा"),
        setOf("meet", "meeting", "meetup", "milna", "मिलना", "mulakat", "मुलाकात"),
        setOf("money", "paisa", "paise", "payment", "पैसा", "पैसे", "भुगतान"),
        setOf("job", "work", "career", "naukri", "rozgar", "नौकरी", "रोजगार"),
        setOf("exam", "test", "paper", "pariksha", "परीक्षा"),
        setOf("birthday", "bday", "janamdin", "जन्मदिन"),
        setOf("food", "meal", "dinner", "lunch", "khana", "खाना"),
        setOf("home", "house", "ghar", "घर"),
        setOf("college", "university", "campus", "कॉलेज", "विश्वविद्यालय"),
        setOf("phone", "mobile", "handset", "फोन", "मोबाइल"),
        setOf("hobby", "hobbies", "interest", "interests", "shauk", "pasand", "शौक", "रुचि", "रुचियां"),
        setOf("favourite", "favorite", "favourites", "favorites", "pasandida", "पसंदीदा"),
        setOf("plan", "planning", "schedule", "योजना"),
        setOf("gift", "present", "tohfa", "उपहार", "तोहफा"),
        setOf("school", "class", "teacher", "study", "padhai", "vidyalaya", "स्कूल", "कक्षा", "शिक्षक", "पढ़ाई", "विद्यालय"),
        setOf("health", "doctor", "hospital", "clinic", "medicine", "sehat", "tabiyat", "डॉक्टर", "अस्पताल", "दवाई", "स्वास्थ्य", "तबियत"),
        setOf("wedding", "marriage", "shaadi", "vivah", "शादी", "विवाह"),
        setOf("event", "party", "function", "celebration", "समारोह", "कार्यक्रम"),
        setOf("message", "text", "reply", "chat", "baat", "संदेश", "जवाब", "बात"),
        setOf("friend", "friends", "dost", "yaar", "दोस्त", "मित्र", "यार"),
        setOf("family", "parivaar", "gharwale", "परिवार", "घरवाले", "कुटुंब"),
        setOf("brother", "bhai", "bhaiya", "भाई", "भैया"),
        setOf("sister", "behen", "didi", "बहन", "दीदी"),
        setOf("mother", "mom", "mum", "maa", "माँ", "माता"),
        setOf("father", "dad", "papa", "पापा", "पिता"),
        setOf("shop", "store", "market", "bazaar", "dukan", "दुकान", "बाजार", "मार्केट"),
        setOf("train", "rail", "railway", "ticket", "station", "ट्रेन", "रेल", "रेलवे", "टिकट", "स्टेशन"),
        setOf("bus", "metro", "flight", "airport", "बस", "मेट्रो", "विमान", "हवाईजहाज")
    )
    private val stopWords = setOf(
        "the", "and", "for", "that", "this", "with", "you", "your", "are", "was",
        "were", "have", "has", "had", "but", "not", "what", "when", "where", "how",
        "why", "who", "from", "they", "them", "then", "there", "their", "about",
        "just", "like", "okay", "yeah", "yes", "hey", "hello", "will", "would",
        "could", "should", "can", "did", "hai", "hain", "tha", "thi", "the", "aur",
        "hai", "ho", "ki", "ka", "ke", "ko", "me", "mein", "mai", "kya", "kaise",
        "kab", "kyun", "nahi", "nahin", "haan", "han", "tum", "aap", "hum", "mera",
        "meri", "mere", "tera", "teri", "tere", "yeh", "woh", "toh", "bhi", "ab", "liye", "karte", "karti", "karta", "karna", "karne",
        "kal", "bas", "kar", "karo", "raha", "rahi", "rahe", "main", "mujhe", "tumhe", "tumko", "aapko", "humko", "unko", "usse", "isko",
        // Common Devanagari function words add noise to lexical retrieval but carry little topic meaning.
        "और", "के", "की", "का", "को", "में", "से", "पर", "यह", "वह", "है", "हैं", "था", "थी", "थे",
        "मैं", "हम", "तुम", "आप", "नहीं", "भी", "तो", "जो", "क्या", "कैसे", "कब", "क्यों", "लिए",
        "कर", "करें", "करना", "रहा", "रही", "रहे", "इस", "उस", "उन", "अपना", "अपनी", "अपने", "हुआ", "हुई", "हुए", "होना", "होगा", "करता", "करती", "करते", "जैसे", "जैसा", "जैसी", "तक", "जब", "जहां", "कहाँ", "किस", "किसी", "सब", "कुछ", "बहुत", "बारे"
    )

    /**
     * Production entry point. Each bounded database read/write gets its own access lease,
     * while token extraction and signal classification run between leases. This prevents
     * a large archive indexing pass from holding the maintenance gate during CPU work.
     */
    suspend fun indexConversation(
        context: Context,
        conversationKey: String,
        onProgress: (suspend (progress: ConversationMemoryIndexProgress) -> Unit)? = null
    ): ConversationMemoryIndexResult {
        require(conversationKey.isNotBlank())
        var cursor = DatabaseAccess.scope.withAccess {
            LocalDatabase.get(context).archiveDao().conversationMemoryIndex(conversationKey)?.lastIndexedMessageId ?: 0L
        }
        var processed = 0
        while (true) {
            val batch = DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context).messageDao().messagesAfterIdForIndexing(conversationKey, cursor, BATCH_SIZE)
            }
            if (batch.isEmpty()) break

            // Pure CPU work deliberately happens after the read lease has been released.
            val batchTerms = withContext(Dispatchers.Default) {
                batch.map { message ->
                    ConversationMemoryMessageTerms(
                        messageId = message.id,
                        observedAt = message.receivedAt,
                        terms = extractTerms(message.body)
                    )
                }
            }
            DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context).archiveDao().recordConversationMemoryBatch(conversationKey, batchTerms)
            }
            cursor = batch.last().id
            processed += batch.size
            onProgress?.invoke(ConversationMemoryIndexProgress(ConversationMemoryIndexStage.KEYWORDS, processed))
            if (batch.size < BATCH_SIZE) break
        }

        var signalProcessed = 0
        var signalCursor = DatabaseAccess.scope.withAccess {
            LocalDatabase.get(context).archiveDao().conversationMemoryIndex(conversationKey)?.lastSignalIndexedMessageId ?: 0L
        }
        while (true) {
            val signalBatch = DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context).messageDao().messagesAfterIdForIndexing(conversationKey, signalCursor, BATCH_SIZE)
            }
            if (signalBatch.isEmpty()) break

            // Regex classification is also outside the database lease.
            val signalInputs = withContext(Dispatchers.Default) {
                signalBatch.map { message ->
                    ConversationMemoryMessageSignals(
                        messageId = message.id,
                        observedAt = message.receivedAt,
                        signalTypes = extractSignals(message.body)
                    )
                }
            }
            DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context).archiveDao().recordConversationMemorySignalsBatch(conversationKey, signalInputs)
            }
            signalCursor = signalBatch.last().id
            signalProcessed += signalBatch.size
            onProgress?.invoke(ConversationMemoryIndexProgress(ConversationMemoryIndexStage.SIGNALS, signalProcessed))
            if (signalBatch.size < BATCH_SIZE) break
        }

        val finalIndex = DatabaseAccess.scope.withAccess {
            val archive = LocalDatabase.get(context).archiveDao()
            archive.conversationMemoryIndex(conversationKey) to archive.conversationMemoryTerms(conversationKey, 12)
        }
        return ConversationMemoryIndexResult(
            processedThisRun = processed,
            totalIndexed = finalIndex.first?.indexedMessageCount ?: 0,
            lastIndexedMessageId = finalIndex.first?.lastIndexedMessageId ?: 0L,
            topicSignals = finalIndex.second
        )
    }

    suspend fun indexConversation(
        messageDao: MessageDao,
        archiveDao: ArchiveDao,
        conversationKey: String,
        onProgress: (suspend (progress: ConversationMemoryIndexProgress) -> Unit)? = null
    ): ConversationMemoryIndexResult {
        require(conversationKey.isNotBlank())
        var cursor = archiveDao.conversationMemoryIndex(conversationKey)?.lastIndexedMessageId ?: 0L
        var processed = 0
        while (true) {
            val batch = messageDao.messagesAfterIdForIndexing(conversationKey, cursor, BATCH_SIZE)
            if (batch.isEmpty()) break
            val batchTerms = withContext(Dispatchers.Default) {
                batch.map { message ->
                    ConversationMemoryMessageTerms(
                        messageId = message.id,
                        observedAt = message.receivedAt,
                        terms = extractTerms(message.body)
                    )
                }
            }
            archiveDao.recordConversationMemoryBatch(conversationKey, batchTerms)
            cursor = batch.last().id
            processed += batch.size
            onProgress?.invoke(ConversationMemoryIndexProgress(ConversationMemoryIndexStage.KEYWORDS, processed))
            if (batch.size < BATCH_SIZE) break
        }
        // This cursor is separate from keyword indexing so a future app update can
        // backfill newly introduced signal types across already-indexed old messages.
        var signalProcessed = 0
        var signalCursor = archiveDao.conversationMemoryIndex(conversationKey)?.lastSignalIndexedMessageId ?: 0L
        while (true) {
            val signalBatch = messageDao.messagesAfterIdForIndexing(conversationKey, signalCursor, BATCH_SIZE)
            if (signalBatch.isEmpty()) break
            val signalInputs = withContext(Dispatchers.Default) {
                signalBatch.map { message ->
                    ConversationMemoryMessageSignals(
                        messageId = message.id,
                        observedAt = message.receivedAt,
                        signalTypes = extractSignals(message.body)
                    )
                }
            }
            archiveDao.recordConversationMemorySignalsBatch(conversationKey, signalInputs)
            signalCursor = signalBatch.last().id
            signalProcessed += signalBatch.size
            onProgress?.invoke(ConversationMemoryIndexProgress(ConversationMemoryIndexStage.SIGNALS, signalProcessed))
            if (signalBatch.size < BATCH_SIZE) break
        }
        val index = archiveDao.conversationMemoryIndex(conversationKey)
        return ConversationMemoryIndexResult(
            processedThisRun = processed,
            totalIndexed = index?.indexedMessageCount ?: 0,
            lastIndexedMessageId = index?.lastIndexedMessageId ?: 0L,
            topicSignals = archiveDao.conversationMemoryTerms(conversationKey, 12)
        )
    }

    private val signalPatterns = mapOf(
        "plan" to listOf(
            Regex("""\b(?:let's|lets|we should|we could|plan to|planning to|shall we|meet(?:ing)?|schedule|book|trip|visit)\b""", RegexOption.IGNORE_CASE),
            Regex("""(?:kal milte|milte hain|plan banate|baat karenge|call karna|milna hai|jana hai|jaana hai|कल मिलते|मिलते हैं|अगले हफ्ते|कल मिलना)""", RegexOption.IGNORE_CASE)
        ),
        "commitment" to listOf(
            Regex("""\b(?:i will|i'll|i can|i promise|will send|will share|will call|bhej dunga|bhej dungi|kar dunga|kar dungi|karunga|karungi|bhejunga|bhejungi)\b""", RegexOption.IGNORE_CASE),
            Regex("""(?:भेज दूंगा|भेज दूँगा|भेज दूंगी|भेज दूँगी|कर दूंगा|कर दूँगा|कर दूंगी|कर दूँगी)""")
        ),
        "decision" to listOf(
            Regex("""\b(?:we decided|agreed|finalized|confirmed|decided to|we'll go with|done then|fixed it|decide kar liya|final kar diya)\b""", RegexOption.IGNORE_CASE),
            Regex("""(?:तय कर लिया|फाइनल कर दिया|सहमत|मंजूर)""")
        ),
        "date" to listOf(
            Regex("""\b(?:tomorrow|today|tonight|next week|this weekend|monday|tuesday|wednesday|thursday|friday|saturday|sunday|deadline|due date|exam on|kal|parso|agle hafte|iss weekend)\b""", RegexOption.IGNORE_CASE),
            Regex("""(?:कल|परसों|अगले हफ्ते|इस वीकेंड|आज|कल रात)""")
        ),
        "preference" to listOf(
            Regex("""\b(?:i (?:really )?(?:like|love|prefer|enjoy|hate|dislike)|i do not like|i don't like|my favourite|my favorite)\b""", RegexOption.IGNORE_CASE),
            Regex("""(?:mujhe .* pasand|mujhe pasand|mera pasandida|meri pasand|मुझे .* पसंद|मुझे पसंद|मेरा पसंदीदा|मेरी पसंद)""", RegexOption.IGNORE_CASE)
        ),
        "milestone" to listOf(
            Regex("""\b(?:got admission|graduated|passed (?:the )?(?:exam|test)|started (?:a )?job|joined (?:the )?(?:company|college)|got promoted|result is out|got selected|won the (?:match|competition)|moved to)\b""", RegexOption.IGNORE_CASE),
            Regex("""(?:admission mil gaya|pass ho gaya|pass ho gayi|job lag gayi|naukri mil gayi|select ho gaya|select ho gayi|परिणाम आ गया|पास हो गया|पास हो गई|नौकरी मिल गई|चयन हो गया)""")
        ),
        "reminder" to listOf(
            Regex("""\b(?:remember to|don't forget|do not forget|remind me|please remind|keep in mind)\b""", RegexOption.IGNORE_CASE),
            Regex("""(?:yaad rakhna|yaad dilana|yaad dila dena|याद रखना|याद दिलाना|याद दिला देना)""", RegexOption.IGNORE_CASE)
        )
    )

    /** Candidate markers only; the source message remains the evidence and must be reviewed. */
    internal fun extractSignals(body: String): List<String> =
        signalPatterns.filterValues { patterns ->
            patterns.any { it.containsMatchIn(body.take(MAX_MESSAGE_CHARS_FOR_INDEXING)) }
        }.keys.toList()

    /** Route explicit questions about plans, promises, decisions and dates to their evidence rows. */
    internal fun signalTypesForQuery(query: String): List<String> {
        val text = query.take(MAX_QUERY_CHARS_FOR_EXPANSION).lowercase(Locale.ROOT)
        fun containsTerm(term: String): Boolean {
            val phrasePattern = term.split(Regex("""\s+"""))
                .joinToString("""\s+""") { Regex.escape(it) }
            return Regex(
                """(?<![\p{L}\p{M}\p{N}])$phrasePattern(?![\p{L}\p{M}\p{N}])"""
            ).containsMatchIn(text)
        }
        return buildList {
            if (listOf("plan", "planning", "meet", "meeting", "trip", "schedule", "visit", "milte", "jana", "जाना", "मिलना").any(::containsTerm)) add("plan")
            if (listOf("promise", "commit", "will", "send", "share", "call", "bhej", "karunga", "कर दू", "भेज दू").any(::containsTerm)) add("commitment")
            if (listOf("decide", "decision", "agree", "agreed", "final", "confirm", "तय", "सहमत", "फाइनल").any(::containsTerm)) add("decision")
            if (listOf("when", "date", "tomorrow", "today", "tonight", "next week", "weekend", "deadline", "kal", "parso", "कल", "परसों", "हफ्ते").any(::containsTerm)) add("date")
            if (listOf("like", "love", "prefer", "favourite", "favorite", "preference", "hobby", "hobbies", "interest", "interests", "shauk", "pasand", "शौक", "रुचि", "रुचियां", "पसंद", "पसंदीदा").any(::containsTerm)) add("preference")
            if (listOf("milestone", "graduated", "admission", "passed", "result", "selected", "promoted", "job", "नौकरी", "परिणाम", "पास", "चयन").any(::containsTerm)) add("milestone")
            if (listOf("remember", "remind", "reminder", "forget", "yaad", "याद").any(::containsTerm)) add("reminder")
        }.distinct()
    }

    /**
     * Counts a synonym family once even when a message repeats several equivalent
     * words. Distinct user-entered concepts still contribute independently.
     */
    internal fun countDistinctQueryConceptMatches(
        queryTerms: Set<String>,
        messageTerms: Set<String>
    ): Int {
        val relevantGroups = querySynonymGroups.filter { group -> group.any { it in queryTerms } }
        val groupedTerms = relevantGroups.flatMap { it }.toSet()
        val groupMatches = relevantGroups.count { group -> group.any { it in messageTerms } }
        val directMatches = queryTerms.count { it !in groupedTerms && it in messageTerms }
        return groupMatches + directMatches
    }

    /** Transparent lexical expansion, not embedding-based semantic search. */
    internal fun expandQueryTerms(query: String, maxTerms: Int = 24): List<String> {
        require(maxTerms > 0)
        val boundedQuery = query.take(MAX_QUERY_CHARS_FOR_EXPANSION)
        val base = tokenPattern.findAll(boundedQuery.lowercase(Locale.ROOT)).map { it.value }
            .filter { it.length <= MAX_TOKEN_CHARS }
            .filterNot { it in stopWords }.distinct().toList()
        val expanded = LinkedHashSet<String>()
        // Preserve every distinct user-entered term before spending the budget on synonyms.
        base.forEach { expanded += it }
        base.forEach { term ->
            querySynonymGroups.firstOrNull { term in it }?.forEach { expanded += it }
        }
        return expanded.take(maxTerms)
    }

    internal fun extractTerms(body: String): List<String> =
        tokenPattern.findAll(body.take(MAX_MESSAGE_CHARS_FOR_INDEXING).lowercase(Locale.ROOT))
            .map { it.value }
            .filter { it.length <= MAX_TOKEN_CHARS }
            .filterNot { it in stopWords || it.all(Char::isDigit) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(TERMS_PER_MESSAGE)
            .map { it.key }
}
