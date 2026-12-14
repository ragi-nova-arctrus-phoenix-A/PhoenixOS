package app.socialos.intelligence

import app.socialos.data.SocialMessage

/** Converts user-selected plain text lines into an in-memory sample without archiving them. */
object WritingStyleSampleParser {
    const val MAX_SAMPLE_MESSAGES = 2_000

    fun parseLines(
        text: String,
        timestampBaseMillis: Long = System.currentTimeMillis()
    ): List<SocialMessage> {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
        require(lines.size <= MAX_SAMPLE_MESSAGES) {
            "A pasted sample can contain at most $MAX_SAMPLE_MESSAGES messages."
        }
        return lines.mapIndexed { index, body ->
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
    }
}
