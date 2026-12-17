package app.socialos.intelligence

import app.socialos.data.PersonInsight
import app.socialos.data.PersonInsightEvidence
import app.socialos.data.SocialMessage
import java.security.MessageDigest
import java.util.Locale

/** Deterministic local topic observations only; never infers personality, feelings, demographics, or relationships. */
object LocalPersonInsightAnalyzer {
    // Keep persisted evidence bounded while retaining the newest examples.
    private const val MAX_EVIDENCE_PER_INSIGHT = 50

    private data class Topic(val key: String, val label: String, val terms: Set<String>)

    private val topics = listOf(
        Topic("study", "Study and learning", setOf("study", "studying", "exam", "exams", "homework", "assignment", "class", "school", "college", "revision", "padhai", "padhna", "pariksha", "imtihan", "पढ़ाई", "पढ़ना", "परीक्षा", "स्कूल", "कॉलेज")),
        Topic("work", "Work and projects", setOf("work", "working", "project", "projects", "office", "meeting", "deadline", "task", "kaam", "naukri", "काम", "नौकरी", "दफ्तर")),
        Topic("travel", "Travel and places", setOf("travel", "trip", "trips", "train", "flight", "hotel", "journey", "vacation", "holiday", "safar", "yatra", "ghoomna", "ghoomne", "यात्रा", "सफर", "घूमना", "ट्रेन", "छुट्टी")),
        Topic("food", "Food and meals", setOf("food", "lunch", "dinner", "breakfast", "recipe", "restaurant", "cooking", "coffee", "khana", "khaana", "nashta", "chai", "bhojan", "खाना", "नाश्ता", "चाय", "भोजन")),
        Topic("entertainment", "Movies and entertainment", setOf("movie", "movies", "film", "films", "series", "episode", "show", "music", "song", "songs", "gaana", "gaane", "gana", "गाना", "गाने", "फिल्म", "संगीत")),
        Topic("sports", "Sports and games", setOf("sport", "sports", "cricket", "football", "match", "matches", "game", "games", "team", "khel", "khelna", "खेल", "क्रिकेट", "मैच")),
        Topic("technology", "Technology", setOf("technology", "tech", "computer", "phone", "app", "apps", "software", "coding", "code", "programming", "takneek", "mobile", "तकनीक", "मोबाइल", "कंप्यूटर", "ऐप", "कोडिंग"))
    )

    private val wordSeparator = Regex("[^\\p{L}\\p{M}\\p{N}]+")

    data class Draft(val insight: PersonInsight, val evidence: List<PersonInsightEvidence>)

    /** Incremental accumulator for stable newest-first keyset pages. Deduplication is page-local because the database cursor cannot return a persisted row twice. Evidence remains capped per topic. */
    class Accumulator internal constructor(private val contactId: String, private val now: Long) {
        private var authoredCount = 0
        private val matchCounts = LocalPersonInsightAnalyzer.topics.associate { it.key to 0 }.toMutableMap()
        private val evidence = LocalPersonInsightAnalyzer.topics.associate { it.key to mutableListOf<SocialMessage>() }

        fun addPage(newestFirstMessages: List<SocialMessage>) {
            // The keyset DAO pages persisted rows by (receivedAt, id), so pages never overlap.
            // Keep a page-local set as a defensive guard without retaining every archive ID.
            val seenPageIds = HashSet<Long>()
            newestFirstMessages.forEach { message ->
                if (message.isOutgoing || message.id <= 0L || message.body.isBlank() || !seenPageIds.add(message.id)) return@forEach
                authoredCount += 1
                val terms = message.body.lowercase(Locale.ROOT).split(LocalPersonInsightAnalyzer.wordSeparator).filter(String::isNotBlank).toSet()
                LocalPersonInsightAnalyzer.topics.forEach { topic ->
                    if (terms.any { it in topic.terms }) {
                        matchCounts[topic.key] = (matchCounts[topic.key] ?: 0) + 1
                        val retained = evidence.getValue(topic.key)
                        if (retained.size < LocalPersonInsightAnalyzer.MAX_EVIDENCE_PER_INSIGHT) retained += message
                    }
                }
            }
        }

        fun finish(): List<Draft> {
            if (authoredCount < 3) return emptyList()
            return LocalPersonInsightAnalyzer.topics.mapNotNull { topic ->
                val count = matchCounts[topic.key] ?: 0
                if (count < 3) return@mapNotNull null
                val newest = evidence.getValue(topic.key)
                val insightId = LocalPersonInsightAnalyzer.stableId(contactId, topic.key)
                val evidenceRows = newest.asReversed().map { message ->
                    PersonInsightEvidence(insightId, message.id, message.conversationKey, message.receivedAt)
                }
                val prevalence = (count.toFloat() / authoredCount.toFloat()).coerceIn(0f, 1f)
                Draft(
                    PersonInsight(
                        insightId, contactId, "Recurring topic",
                        "This person has discussed " + topic.label.lowercase(Locale.ROOT) + " in " + count + " separate messages.",
                        prevalence, "observed", "active", now, now, newest.firstOrNull()?.receivedAt ?: now
                    ),
                    evidenceRows
                )
            }
        }
    }

    fun newAccumulator(contactId: String, now: Long): Accumulator {
        require(contactId.isNotBlank())
        return Accumulator(contactId, now)
    }

    fun analyse(contactId: String, messages: List<SocialMessage>, now: Long): List<Draft> {
        require(contactId.isNotBlank())
        val newestFirst = messages.withIndex()
            .sortedWith(compareByDescending<IndexedValue<SocialMessage>> { it.value.receivedAt }.thenByDescending { it.index })
            .map { it.value }
        return newAccumulator(contactId, now).apply { addPage(newestFirst) }.finish()
    }
    private fun stableId(contactId: String, key: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest("$contactId|recurring_topic|$key".toByteArray(Charsets.UTF_8))
            .take(16)
            .joinToString("") { "%02x".format(it) }
}
