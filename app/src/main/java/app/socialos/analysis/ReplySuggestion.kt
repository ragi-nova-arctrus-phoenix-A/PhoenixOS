package app.socialos.analysis

enum class ReplyTone { NATURAL, FRIENDLY, THOUGHTFUL }

data class ReplySuggestion(
    val tone: ReplyTone,
    val text: String,
    val rationale: String? = null
)

/**
 * Local-only inference contract. A concrete model runtime will implement this;
 * no network-backed implementation is permitted.
 */
interface LocalReplyEngine {
    suspend fun suggestReplies(context: ConversationContext): List<ReplySuggestion>
}
