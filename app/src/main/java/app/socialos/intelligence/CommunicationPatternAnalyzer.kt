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
    fun analyse(messages: List<SocialMessage>): CommunicationPatternSummary {
        val unique = messages.asSequence().filter { it.id > 0L && it.body.isNotBlank() }.distinctBy { it.id }.toList()
        val person = unique.filter { !it.isOutgoing }
        val user = unique.filter { it.isOutgoing }
        val averageWords = if (person.isEmpty()) 0 else (person.sumOf { wordCount(it.body) }.toDouble() / person.size).roundToInt()
        return CommunicationPatternSummary(
            personMessageCount = person.size,
            userMessageCount = user.size,
            averagePersonWords = averageWords,
            personQuestionPercent = percent(person.count { it.body.contains('?') }, person.size),
            personEmojiPercent = percent(person.count { containsEmoji(it.body) }, person.size),
            sampleMessageIds = person.sortedByDescending { it.receivedAt }.take(5).map { it.id }
        )
    }
    private fun wordCount(value: String): Int = value.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    private fun percent(part: Int, total: Int): Int = if (total == 0) 0 else (part.toDouble() * 100.0 / total).roundToInt()
    private fun containsEmoji(value: String): Boolean = value.codePoints().anyMatch { cp ->
        cp in 0x1F300..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x1F1E6..0x1F1FF
    }
}
