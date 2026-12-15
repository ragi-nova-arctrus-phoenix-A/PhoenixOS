package app.socialos.intelligence

import java.util.Locale

/** A clearly labelled starter reply. These are local rules-based drafts, not model output. */
data class ReplyDraft(val style: ReplyStyle, val text: String)

enum class ReplyStyle(val label: String) {
    NATURAL("Natural"), FRIENDLY("Friendly"), THOUGHTFUL("Thoughtful")
}

/** Conservative offline fallback. Suggestions are drafts only and are never sent. */
object OfflineReplyDraftEngine {
    fun create(
        incomingMessage: String,
        replyLanguage: ReplyLanguagePreference = ReplyLanguagePreference.ENGLISH
    ): List<ReplyDraft> {
        val message = incomingMessage.trim()
        if (message.isBlank()) return emptyList()
        val normalized = message.lowercase(Locale.ROOT)
        val replies = when (replyLanguage) {
            ReplyLanguagePreference.ENGLISH -> when {
                normalized.startsWith("thanks") || normalized.startsWith("thank you") ||
                    normalized.startsWith("thx") || normalized == "ty" -> listOf(
                    "You're welcome!", "Of course! 😊", "Anytime. I'm glad I could help."
                )
                Regex("^(hey|heyy|hi|hello|hii|good morning|good evening|good night)\\b").containsMatchIn(normalized) -> listOf(
                    "Hey! How's it going?", "Heyy! 😊 What's up?", "Hey, good to hear from you. How have you been?"
                )
                normalized.startsWith("sorry") || normalized.startsWith("my bad") ||
                    normalized.startsWith("i apologise") || normalized.startsWith("i apologize") -> listOf(
                    "Thanks for saying that. I appreciate it.", "It's okay, I hear you.",
                    "I appreciate you acknowledging it. We can talk it through."
                )
                message.endsWith("?") -> listOf(
                    "Let me think about that for a moment.",
                    "Good question 😄 Let me think it through.",
                    "I want to give you a proper answer, so let me think about it."
                )
                else -> listOf(
                    "Got it, thanks for letting me know.", "Ahh, got you! 😊",
                    "I hear you. I'll give that a bit of thought before I respond properly."
                )
            }
            ReplyLanguagePreference.HINGLISH -> when {
                normalized.startsWith("thanks") || normalized.startsWith("thank you") ||
                    normalized.startsWith("thx") || normalized == "ty" -> listOf(
                    "Koi baat nahi!", "Arey, bilkul! 😊", "Anytime. Help karke achha laga."
                )
                Regex("^(hey|heyy|hi|hello|hii|good morning|good evening|good night)\\b").containsMatchIn(normalized) -> listOf(
                    "Hey! Kya haal hai?", "Heyy! 😊 Kya chal raha hai?", "Hey, tumse baat karke achha laga. Kaise ho?"
                )
                normalized.startsWith("sorry") || normalized.startsWith("my bad") ||
                    normalized.startsWith("i apologise") || normalized.startsWith("i apologize") -> listOf(
                    "Thanks bolne ke liye. I appreciate it.", "It's okay, samajh aaya.",
                    "I appreciate ki tumne acknowledge kiya. Hum araam se baat kar sakte hain."
                )
                message.endsWith("?") -> listOf(
                    "Ek minute do, thoda sochne do.",
                    "Good question 😄 Thoda sochne do.",
                    "Iska proper answer dene ke liye mujhe thoda sochna hoga."
                )
                else -> listOf(
                    "Got it, batane ke liye thanks.", "Achha, samajh aaya! 😊",
                    "I hear you. Is baare mein thoda soch kar baat karte hain."
                )
            }
        }
        return ReplyStyle.entries.mapIndexed { index, style -> ReplyDraft(style, replies[index]) }
    }
}
