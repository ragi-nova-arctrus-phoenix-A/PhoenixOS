package app.socialos.intelligence

import app.socialos.data.SocialMessage
import kotlin.math.abs
import kotlin.math.roundToInt

data class WritingStyleDeviation(
    val baselineMessageCount: Int,
    val sampleMessageCount: Int,
    val differenceScore: Int,
    val notableDifferences: List<String>,
    val exampleMessages: List<String>,
    val needsReview: Boolean
)

/** Compares a selected batch of outgoing messages against other user-authored messages. */
object WritingStyleDeviationAnalyzer {
    fun compare(baselineMessages: List<SocialMessage>, sampleMessages: List<SocialMessage>): WritingStyleDeviation? {
        val baseline = CommunicationStyleAnalyzer.analyze(baselineMessages.filter { it.isOutgoing })
        val sample = CommunicationStyleAnalyzer.analyze(sampleMessages.filter { it.isOutgoing })
        if (baseline.messageCount < 30 || sample.messageCount < 8) return null

        val differences = listOf(
            "Average message length" to relativeDifference(baseline.averageWords, sample.averageWords),
            "Short-message frequency" to abs(baseline.shortMessagePercent - sample.shortMessagePercent),
            "Question frequency" to abs(baseline.questionPercent - sample.questionPercent),
            "Exclamation frequency" to abs(baseline.exclamationPercent - sample.exclamationPercent),
            "Emoji frequency" to abs(baseline.emojiMessagePercent - sample.emojiMessagePercent),
            "Lowercase starts" to abs(baseline.lowercaseStartPercent - sample.lowercaseStartPercent),
            "Greeting frequency" to abs(baseline.greetingPercent - sample.greetingPercent)
        )
        val score = differences.map { it.second }.average().roundToInt().coerceIn(0, 100)
        val notable = differences.filter { it.second >= 25 }.sortedByDescending { it.second }.map { it.first }
        return WritingStyleDeviation(
            baselineMessageCount = baseline.messageCount,
            sampleMessageCount = sample.messageCount,
            differenceScore = score,
            notableDifferences = notable,
            exampleMessages = sampleMessages.filter { it.isOutgoing && it.body.isNotBlank() }.take(5).map { it.body.take(240) },
            needsReview = score >= 30
        )
    }

    private fun relativeDifference(a: Int, b: Int): Int {
        val denominator = maxOf(1, a, b)
        return (abs(a - b).toDouble() * 100.0 / denominator).roundToInt()
    }
}
