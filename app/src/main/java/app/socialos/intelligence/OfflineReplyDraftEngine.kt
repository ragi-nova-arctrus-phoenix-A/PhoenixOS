package app.socialos.intelligence

/** A clearly labelled starter reply. These are local rules-based drafts, not model output. */
data class ReplyDraft(val style: ReplyStyle, val text: String)

enum class ReplyStyle(val label: String) {
    NATURAL("Natural"), FRIENDLY("Friendly"), THOUGHTFUL("Thoughtful")
}

/** Conservative offline fallback. Suggestions are drafts only and are never sent. */
object OfflineReplyDraftEngine {
    fun create(incomingMessage: String): List<ReplyDraft> {
        val message = incomingMessage.trim()
        if (message.isBlank()) return emptyList()
        val normalized = message.lowercase()
        val replies = when {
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
        return ReplyStyle.entries.mapIndexed { index, style -> ReplyDraft(style, replies[index]) }
    }
}
