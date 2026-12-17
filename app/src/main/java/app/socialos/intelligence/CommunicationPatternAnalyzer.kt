package app.socialos.intelligence

import app.socialos.data.SocialMessage
import kotlin.math.roundToInt

/** Descriptive, non-psychological statistics from an explicitly linked two-person message thread. */
data class CommunicationPatternSummary(
    val personMessageCount: Int,
    val userMessageCount: Int,
    val averagePersonWords: Int,
    val personQuestionPercent: Int,
    val personEmojiPercent: Int,
    val sampleMessageIds: List<Long>,
    /** Number of distinct explicitly linked conversations represented in this sample. */
    val linkedConversationCount: Int = 0,
    /** Distinct UTC calendar-day buckets represented by incoming person messages. */
    val personActiveDayCount: Int = 0,
    /** Distinct UTC calendar-day buckets represented by outgoing user messages. */
    val userActiveDayCount: Int = 0,
    /** Longest incoming message in whitespace-delimited words. */
    val longestPersonMessageWords: Int = 0
)

object CommunicationPatternAnalyzer {

    private const val MILLIS_PER_DAY = 86_400_000L

    /**
     * Bounded-memory accumulator for stable newest-first DAO pages. Only five
     * incoming examples and small distinct-day/conversation sets are retained.
     */
    class Accumulator internal constructor() {
        private var personCount = 0
        private var userCount = 0
        private var personWordTotal = 0L
        private var questionCount = 0
        private var emojiCount = 0
        private var longestPersonWords = 0
        private val conversationKeys = mutableSetOf<String>()
        private val personActiveDays = mutableSetOf<Long>()
        private val userActiveDays = mutableSetOf<Long>()
        private val sampleMessages = mutableListOf<SocialMessage>()

        fun addNewestFirst(page: List<SocialMessage>) {
            val seenPageIds = HashSet<Long>()
            page.forEach { message ->
                if (message.id <= 0L || message.body.isBlank() || !seenPageIds.add(message.id)) return@forEach
                if (message.conversationKey.isNotBlank()) conversationKeys += message.conversationKey
                if (message.isOutgoing) {
                    userCount++
                    userActiveDays += Math.floorDiv(message.receivedAt, MILLIS_PER_DAY)
                } else {
                    personCount++
                    personActiveDays += Math.floorDiv(message.receivedAt, MILLIS_PER_DAY)
                    val words = CommunicationPatternAnalyzer.wordCount(message.body)
                    personWordTotal += words
                    longestPersonWords = maxOf(longestPersonWords, words)
                    if (CommunicationTextSignals.containsQuestionMark(message.body)) questionCount++
                    if (CommunicationTextSignals.containsEmoji(message.body)) emojiCount++
                    sampleMessages += message
                    sampleMessages.sortWith(
                        compareByDescending<SocialMessage> { it.receivedAt }.thenBy { it.id }
                    )
                    if (sampleMessages.size > 5) sampleMessages.removeAt(sampleMessages.lastIndex)
                }
            }
        }

        fun finish(): CommunicationPatternSummary = CommunicationPatternSummary(
            personMessageCount = personCount,
            userMessageCount = userCount,
            averagePersonWords = if (personCount == 0) 0 else
                (personWordTotal.toDouble() / personCount).roundToInt(),
            personQuestionPercent = CommunicationPatternAnalyzer.percent(questionCount, personCount),
            personEmojiPercent = CommunicationPatternAnalyzer.percent(emojiCount, personCount),
            sampleMessageIds = sampleMessages.map { it.id },
            linkedConversationCount = conversationKeys.size,
            personActiveDayCount = personActiveDays.size,
            userActiveDayCount = userActiveDays.size,
            longestPersonMessageWords = longestPersonWords
        )
    }

    fun newAccumulator(): Accumulator = Accumulator()

    private const val MILLIS_PER_DAY = 86_400_000L
    private val wordPattern = Regex("\\S+")

    fun analyse(messages: List<SocialMessage>): CommunicationPatternSummary {
        // Duplicate archive rows must not bias communication statistics. Keep the
        // newest version of each persisted message, with later input winning ties.
        val unique = messages.withIndex()
            .filter { it.value.id > 0L && it.value.body.isNotBlank() }
            .sortedWith(
                compareByDescending<IndexedValue<SocialMessage>> { it.value.receivedAt }
                    .thenByDescending { it.index }
            )
            .distinctBy { it.value.id }
            .map { it.value }
        val person = unique.filter { !it.isOutgoing }
        val user = unique.filter { it.isOutgoing }
        val averageWords = if (person.isEmpty()) 0 else {
            (person.sumOf { wordCount(it.body).toLong() }.toDouble() / person.size).roundToInt()
        }
        return CommunicationPatternSummary(
            personMessageCount = person.size,
            userMessageCount = user.size,
            averagePersonWords = averageWords,
            personQuestionPercent = percent(person.count { CommunicationTextSignals.containsQuestionMark(it.body) }, person.size),
            personEmojiPercent = percent(person.count { CommunicationTextSignals.containsEmoji(it.body) }, person.size),
            sampleMessageIds = person.take(5).map { it.id },
            linkedConversationCount = unique.map { it.conversationKey }.filter(String::isNotBlank).distinct().size,
            personActiveDayCount = person.map { Math.floorDiv(it.receivedAt, MILLIS_PER_DAY) }.distinct().size,
            userActiveDayCount = user.map { Math.floorDiv(it.receivedAt, MILLIS_PER_DAY) }.distinct().size,
            longestPersonMessageWords = person.maxOfOrNull { wordCount(it.body) } ?: 0
        )
    }

    private fun wordCount(value: String): Int = wordPattern.findAll(value).count()

    private fun percent(part: Int, total: Int): Int =
        if (total == 0) 0 else (part.toDouble() * 100.0 / total).roundToInt()

}
