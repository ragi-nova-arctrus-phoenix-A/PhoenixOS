package app.socialos.intelligence

import java.text.Normalizer

/** Shared Unicode-aware text signals used by the local communication-style analyzers. */
internal object CommunicationTextSignals {
    private val greetingPattern = Regex(
        "^(hi|hey|hello|good morning|good night|gm|gn|namaste|namaskar|salaam|salam|kaise ho|kaisi ho|kya haal|नमस्ते|नमस्कार|सलाम|कैसे हो|कैसी हो)(?:\\b|\\s|[,!.?]|$)",
        RegexOption.IGNORE_CASE
    )

    fun isGreeting(value: String): Boolean =
        greetingPattern.containsMatchIn(Normalizer.normalize(value, Normalizer.Form.NFC))
}
