package app.socialos.intelligence

import app.socialos.data.SocialMessage

enum class ContextMessageDirection { ALL, INCOMING, OUTGOING }

/** Keeps the default context preview compact while allowing review of every prepared message. */
object ContextPreviewWindow {
    const val COLLAPSED_LIMIT = 8

    fun visible(messages: List<SocialMessage>, expanded: Boolean): List<SocialMessage> =
        if (expanded || messages.size <= COLLAPSED_LIMIT) messages else messages.takeLast(COLLAPSED_LIMIT)

    fun filter(
        messages: List<SocialMessage>,
        query: String,
        direction: ContextMessageDirection = ContextMessageDirection.ALL
    ): List<SocialMessage> {
        val normalized = query.trim()
        return messages.filter { message ->
            val directionMatches = when (direction) {
                ContextMessageDirection.ALL -> true
                ContextMessageDirection.INCOMING -> !message.isOutgoing
                ContextMessageDirection.OUTGOING -> message.isOutgoing
            }
            directionMatches && (normalized.isEmpty() ||
                message.platform.contains(normalized, ignoreCase = true) ||
                message.sender.contains(normalized, ignoreCase = true) ||
                (message.isOutgoing && "You".startsWith(normalized, ignoreCase = true)) ||
                message.body.contains(normalized, ignoreCase = true))
        }
    }
}
