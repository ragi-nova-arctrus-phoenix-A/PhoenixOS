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
    private const val MAX_MESSAGE_CHARS_FOR_ANALYSIS = 4_000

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

    fun analyse(contactId: String, messages: List<SocialMessage>, now: Long): List<Draft> {
        require(contactId.isNotBlank())

        // Prefer the newest persisted row when duplicate IDs are present. Archive
        // snapshots can contain stale duplicates during incremental import/update.
        val authored = messages.withIndex()
            .filter { indexed ->
                val message = indexed.value
                !message.isOutgoing && message.id > 0L && message.body.isNotBlank()
            }
            .sortedWith(
                compareByDescending<IndexedValue<SocialMessage>> { it.value.receivedAt }
                    .thenByDescending { it.index }
            )
            .distinctBy { it.value.id }
            .sortedWith(
                compareBy<IndexedValue<SocialMessage>> { it.value.receivedAt }
                    .thenBy { it.index }
            )
            .map { it.value }

        if (authored.size < 3) return emptyList()

        // Tokenize once using locale-independent casing; topic matching must not
        // change when a device uses locale-specific rules such as Turkish dotted I.
        val tokenized = authored.map { message ->
            message to message.body.take(MAX_MESSAGE_CHARS_FOR_ANALYSIS).lowercase(Locale.ROOT)
                .split(wordSeparator)
                .filter(String::isNotBlank)
                .toSet()
        }

        return topics.mapNotNull { topic ->
            val matches = tokenized.filter { (_, terms) -> terms.any { it in topic.terms } }
                .map { it.first }
            if (matches.size < 3) return@mapNotNull null

            val id = stableId(contactId, topic.key)
            val evidence = matches.takeLast(MAX_EVIDENCE_PER_INSIGHT).map { message ->
                PersonInsightEvidence(id, message.id, message.conversationKey, message.receivedAt)
            }
            val prevalence = (matches.size.toFloat() / authored.size.toFloat()).coerceIn(0f, 1f)
            Draft(
                PersonInsight(
                    id,
                    contactId,
                    "Recurring topic",
                    "This person has discussed ${topic.label.lowercase(Locale.ROOT)} in ${matches.size} separate messages.",
                    prevalence,
                    "observed",
                    "active",
                    now,
                    now,
                    matches.maxOf { it.receivedAt }
                ),
                evidence
            )
        }
    }

    /**
     * Parses local-model proposals and accepts only evidence IDs belonging to this person's
     * incoming archived messages. The model cannot create or choose arbitrary evidence.
     */
    fun parseModelObservations(
        contactId: String,
        messages: List<SocialMessage>,
        response: String,
        now: Long
    ): List<Draft> {
        require(contactId.isNotBlank())
        val allowed = messages.filter { !it.isOutgoing && it.id > 0L && it.body.isNotBlank() }
            .distinctBy { it.id }
            .associateBy { it.id }
        if (allowed.size < 3) return emptyList()
        val linePattern = Regex(
            """^\\s*(Recurring topic|Preference|Plan or commitment|Milestone)\\s*\\|\\s*(.{8,240}?)\\s*\\|\\s*message_ids\\s*=\\s*([0-9,\\s]+)\\s*$""",
            RegexOption.IGNORE_CASE
        )
        val result = linkedMapOf<String, Draft>()
        response.lineSequence().take(40).forEach { rawLine ->
            val line = rawLine.trim().removePrefix("- ").removePrefix("* ").trim()
            val match = linePattern.matchEntire(line) ?: return@forEach
            val category = when (match.groupValues[1].lowercase(Locale.ROOT)) {
                "recurring topic" -> "Recurring topic"
                "preference" -> "Preference"
                "plan or commitment" -> "Plan or commitment"
                "milestone" -> "Milestone"
                else -> return@forEach
            }
            val statement = match.groupValues[2].filterNot { it.isISOControl() }.trim().take(240)
            if (statement.length < 8) return@forEach
            val supportingMessages = match.groupValues[3].split(',')
                .mapNotNull { it.trim().toLongOrNull() }
                .distinct()
                .mapNotNull { allowed[it] }
                .sortedWith(compareBy<SocialMessage> { it.receivedAt }.thenBy { it.id })
            if (supportingMessages.size < 3) return@forEach
            val normalized = statement.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
            val insightId = stableId(contactId, "model|$category|$normalized")
            val evidence = supportingMessages.takeLast(MAX_EVIDENCE_PER_INSIGHT).map { message ->
                PersonInsightEvidence(insightId, message.id, message.conversationKey, message.receivedAt)
            }
            val confidence = (0.55f + evidence.size.coerceAtMost(7) * 0.04f).coerceAtMost(0.83f)
            result[insightId] = Draft(
                PersonInsight(
                    insightId = insightId,
                    contactId = contactId,
                    category = category,
                    statement = statement,
                    confidence = confidence,
                    origin = "observed",
                    status = "active",
                    createdAt = now,
                    updatedAt = now,
                    lastObservedAt = supportingMessages.maxOf { it.receivedAt }
                ),
                evidence
            )
        }
        return result.values.toList()
    }

    private fun stableId(contactId: String, key: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest("$contactId|recurring_topic|$key".toByteArray(Charsets.UTF_8))
            .take(16)
            .joinToString("") { "%02x".format(it) }
}
