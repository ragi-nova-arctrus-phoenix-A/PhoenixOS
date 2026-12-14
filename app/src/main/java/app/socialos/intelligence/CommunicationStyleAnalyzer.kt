package app.socialos.intelligence

import app.socialos.data.SocialMessage
import kotlin.math.roundToInt

/**
 * Produces a compact, explainable communication-style profile from messages
 * already marked as outgoing during user-confirmed imports.
 *
 * It deliberately stores aggregate signals only; it does not upload or retain
 * message text and does not infer personality or relationship quality.
 */
data class CommunicationStyleProfile(
    val messageCount: Int,
    val averageWords: Int,
    val shortMessagePercent: Int,
    val questionPercent: Int,
    val exclamationPercent: Int,
    val emojiMessagePercent: Int,
    val lowercaseStartPercent: Int,
    val greetingPercent: Int
)

object CommunicationStyleAnalyzer {
    private val greetingPattern = Regex(
        "^(hi|hey|hello|good morning|good night|gm|gn|namaste|namaskar|salaam|salam|kaise ho|kaisi ho|kya haal|नमस्ते|नमस्कार|सलाम|कैसे हो|कैसी हो)(?:\\b|\\s|[,!.?]|$)",
        RegexOption.IGNORE_CASE
    )

    fun analyze(messages: List<SocialMessage>): CommunicationStyleProfile {
        val outgoing = messages.filter { it.isOutgoing && it.body.isNotBlank() }
        if (outgoing.isEmpty()) {
            return CommunicationStyleProfile(0, 0, 0, 0, 0, 0, 0, 0)
        }

        val bodies = outgoing.map { it.body.trim() }
        val total = bodies.size
        fun percent(predicate: (String) -> Boolean): Int =
            ((bodies.count(predicate) * 100.0) / total).roundToInt()

        val averageWords = (bodies.sumOf { it.split(Regex("\\s+")).size }.toDouble() / total).roundToInt()
        return CommunicationStyleProfile(
            messageCount = total,
            averageWords = averageWords,
            shortMessagePercent = percent { it.split(Regex("\\s+")).size <= 5 },
            questionPercent = percent { it.contains('?') },
            exclamationPercent = percent { it.contains('!') },
            emojiMessagePercent = percent(::containsEmoji),
            lowercaseStartPercent = percent { body ->
                body.firstOrNull { it.isLetter() }?.isLowerCase() == true
            },
            greetingPercent = percent { greetingPattern.containsMatchIn(it) }
        )
    }

    private fun containsEmoji(value: String): Boolean =
        value.codePoints().anyMatch { codePoint ->
            codePoint in 0x1F300..0x1FAFF ||
                codePoint in 0x2600..0x27BF ||
                codePoint in 0x1F1E6..0x1F1FF
        }
}
