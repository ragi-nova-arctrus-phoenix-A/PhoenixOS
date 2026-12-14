package app.socialos.intelligence

import app.socialos.data.SocialMessage

/** Converts user-selected plain text lines into an in-memory sample without archiving them. */
object WritingStyleSampleParser {
    fun parseLines(
        text: String,
        timestampBaseMillis: Long = System.currentTimeMillis()
    ): List<SocialMessage> = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .mapIndexed { index, body ->
            SocialMessage(
                id = index + 1L,
                platform = "Pasted text",
                sender = "You",
                body = body,
                receivedAt = timestampBaseMillis + index,
                conversationKey = "local-pasted-style-sample",
                isOutgoing = true
            )
        }
        .toList()
}
