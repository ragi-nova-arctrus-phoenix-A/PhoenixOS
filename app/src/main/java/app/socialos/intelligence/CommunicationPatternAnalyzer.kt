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
    val sampleMessageIds: List<Long>
)

object CommunicationPatternAnalyzer {
    private val wordPattern = Regex("\\S+")

    /**
     * O(1)-space accumulator for DAO pages ordered by receivedAt DESC, id DESC.
     * The DAO guarantees unique persisted message IDs across pages; unlike the
     * one-shot API, this deliberately does not retain a history-sized seen-ID set.
     */
    class Accumulator internal constructor() {
        private var personCount = 0
        private var userCount = 0
        private var personWordTotal = 0L
        private var questionCount = 0
        private var emojiCount = 0
        private val sampleMessages = mutableListOf<SocialMessage>()

        fun addNewestFirst(page: List<SocialMessage>) {
            page.forEach { message ->
                if (message.id <= 0L || message.body.isBlank()) return@forEach
                if (message.isOutgoing) {
                    userCount++
                } else {
                    personCount++
                    personWordTotal += CommunicationPatternAnalyzer.wordCount(message.body)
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
            sampleMessageIds = sampleMessages.map { it.id }
        )
    }

    fun newAccumulator(): Accumulator = Accumulator()

    fun analyse(messages: List<SocialMessage>): CommunicationPatternSummary {
        // Duplicate archive rows must not bias communication statistics. Keep the
        // newest version of each persisted message, with later input winning ties.
        val unique = messages.withIndex()
            .filter { it.value.id > 0L && it.value.body.isNotBlank() }
            .sortedWith(
                compareByDescending<IndexedValue<SocialMessage>> { it.value.receivedAt }
                    .thenBy { it.value.id }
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
            sampleMessageIds = person.take(5).map { it.id }
        )
    }

    private fun wordCount(value: String): Int = wordPattern.findAll(value).count()

    private fun percent(part: Int, total: Int): Int =
        if (total == 0) 0 else (part.toDouble() * 100.0 / total).roundToInt()

}
