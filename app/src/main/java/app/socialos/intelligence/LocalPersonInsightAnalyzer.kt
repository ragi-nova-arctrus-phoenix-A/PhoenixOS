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

    /**
     * Incremental bounded-memory analyzer. Feed pages in newest-first order; only
     * unique database rows are counted, and only the newest 50 evidence IDs per topic are retained.
     */
    class Accumulator internal constructor(
        private val contactId: String,
        private val now: Long
    ) {
        private val matchCounts = IntArray(LocalPersonInsightAnalyzer.topics.size)
        private val evidence = Array(LocalPersonInsightAnalyzer.topics.size) { mutableListOf<PersonInsightEvidence>() }
        private val latestObservedAt = LongArray(topics.size)
        private var authoredMessageCount = 0

        fun addNewestFirst(page: List<SocialMessage>) {
            page.forEach { message ->
                if (message.isOutgoing || message.id <= 0L || message.body.isBlank()) return@forEach
                authoredMessageCount++
                val terms = message.body.lowercase(Locale.ROOT)
                    .split(LocalPersonInsightAnalyzer.wordSeparator)
                    .filter(String::isNotBlank)
                    .toSet()
                LocalPersonInsightAnalyzer.topics.forEachIndexed { index, topic ->
                    if (terms.any { it in topic.terms }) {
                        matchCounts[index]++
                        latestObservedAt[index] = maxOf(latestObservedAt[index], message.receivedAt)
                        if (evidence[index].size < MAX_EVIDENCE_PER_INSIGHT) {
                            val insightId = LocalPersonInsightAnalyzer.stableId(contactId, topic.key)
                            evidence[index] += PersonInsightEvidence(
                                insightId, message.id, message.conversationKey, message.receivedAt
                            )
                        }
                    }
                }
            }
        }

        fun finish(): List<Draft> {
            if (authoredMessageCount < 3) return emptyList()
            return LocalPersonInsightAnalyzer.topics.mapIndexedNotNull { index, topic ->
                val matches = matchCounts[index]
                if (matches < 3) return@mapIndexedNotNull null
                val id = LocalPersonInsightAnalyzer.stableId(contactId, topic.key)
                val prevalence = (matches.toFloat() / authoredMessageCount.toFloat()).coerceIn(0f, 1f)
                Draft(
                    PersonInsight(
                        id,
                        contactId,
                        "Recurring topic",
                        "This person has discussed ${topic.label.lowercase(Locale.ROOT)} in $matches separate messages.",
                        prevalence,
                        "observed",
                        "active",
                        now,
                        now,
                        latestObservedAt[index]
                    ),
                    evidence[index].sortedWith(compareBy<PersonInsightEvidence> { it.observedAt }.thenBy { it.messageId })
                )
            }
        }

        fun processedMessageCount(): Int = authoredMessageCount
    }

    fun newAccumulator(contactId: String, now: Long): Accumulator {
        require(contactId.isNotBlank())
        return Accumulator(contactId, now)
    }

    /** One-shot compatibility API used by tests and small local callers. */
    fun analyse(contactId: String, messages: List<SocialMessage>, now: Long): List<Draft> {
        require(contactId.isNotBlank())
        val accumulator = Accumulator(contactId, now)
        val newestFirst = messages.withIndex()
            .filter { !it.value.isOutgoing && it.value.id > 0L && it.value.body.isNotBlank() }
            .sortedWith(
                compareByDescending<IndexedValue<SocialMessage>> { it.value.receivedAt }
                    .thenByDescending { it.index }
            )
            .distinctBy { it.value.id }
            .map { it.value }
        accumulator.addNewestFirst(newestFirst)
        return accumulator.finish()
    }

    private fun stableId(contactId: String, key: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest("$contactId|recurring_topic|$key".toByteArray(Charsets.UTF_8))
            .take(16)
            .joinToString("") { "%02x".format(it) }
}
