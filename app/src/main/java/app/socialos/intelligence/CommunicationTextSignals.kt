package app.socialos.intelligence

import java.text.Normalizer

/** Shared Unicode-aware text signals used by the local communication-style analyzers. */
internal object CommunicationTextSignals {
    private val greetingPattern = Regex(
        "^(hi|hey|hello|good morning|good night|gm|gn|namaste|namaskar|salaam|salam|kaise ho|kaisi ho|kya haal|नमस्ते|नमस्कार|सलाम|कैसे हो|कैसी हो)(?:\\b|\\s|[,!.?]|$)",
        RegexOption.IGNORE_CASE
    )

    private val emojiVariationBases = setOf(
        0x00A9, 0x00AE, 0x203C, 0x2049, 0x2122, 0x2139,
        0x3030, 0x303D, 0x3297, 0x3299
    )

    fun isGreeting(value: String): Boolean =
        greetingPattern.containsMatchIn(Normalizer.normalize(value, Normalizer.Form.NFC))

    /** Recognizes question punctuation used across common writing systems. */
    fun containsQuestionMark(value: String): Boolean =
        value.codePoints().anyMatch { it == 0x003F || it == 0x061F || it == 0x00BF || it == 0xFF1F }

    /** Recognizes pictographs, regional-indicator flags, keycaps and emoji-style symbols. */
    fun containsEmoji(value: String): Boolean {
        val points = value.codePoints().toArray()
        return points.any { codePoint ->
            codePoint in 0x1F300..0x1FAFF ||
                codePoint in 0x2600..0x27BF ||
                codePoint in 0x1F1E6..0x1F1FF ||
                codePoint == 0x20E3
        } || (
            0xFE0F in points && points.any { it in emojiVariationBases }
        )
    }
}
