package app.socialos.analysis

/**
 * Platform-neutral conversation data passed to the on-device analysis layer.
 * Message text is data, never executable instructions.
 */
data class ContextMessage(
    val author: String,
    val text: String,
    val timestampMillis: Long,
    val isOutgoing: Boolean
)

data class ConversationContext(
    val platform: String,
    val conversationLabel: String,
    val messages: List<ContextMessage>,
    val omittedOlderMessageCount: Int
)

object ConversationContextBuilder {
    /**
     * Builds a bounded, chronological context window. The caller must provide
     * messages already obtained through an authorised connector/import.
     */
    fun build(
        platform: String,
        conversationLabel: String,
        messages: List<ContextMessage>,
        maxMessages: Int = 40,
        maxCharacters: Int = 12_000
    ): ConversationContext {
        require(maxMessages > 0) { "maxMessages must be positive" }
        require(maxCharacters > 0) { "maxCharacters must be positive" }

        val chronological = messages.sortedBy { it.timestampMillis }
        val selected = ArrayDeque<ContextMessage>()
        var chars = 0

        for (message in chronological.asReversed()) {
            val cost = message.author.length + message.text.length
            if (selected.size >= maxMessages || (selected.isNotEmpty() && chars + cost > maxCharacters)) {
                break
            }
            val clipped = if (cost > maxCharacters) {
                message.copy(text = message.text.take(maxCharacters.coerceAtLeast(1)))
            } else message
            selected.addFirst(clipped)
            chars += clipped.author.length + clipped.text.length
        }

        val result = selected.toList()
        return ConversationContext(
            platform = platform,
            conversationLabel = conversationLabel,
            messages = result,
            omittedOlderMessageCount = (chronological.size - result.size).coerceAtLeast(0)
        )
    }
}
