package app.socialos.intelligence

import app.socialos.data.SocialMessage

/** Keeps the default context preview compact while allowing review of every prepared message. */
object ContextPreviewWindow {
    const val COLLAPSED_LIMIT = 8

    fun visible(messages: List<SocialMessage>, expanded: Boolean): List<SocialMessage> =
        if (expanded || messages.size <= COLLAPSED_LIMIT) messages else messages.takeLast(COLLAPSED_LIMIT)
}
