package app.socialos.intelligence

import app.socialos.data.SocialMessage

/** Converts user-selected plain text lines into an in-memory sample without archiving them. */
object WritingStyleSampleParser {
    const val MAX_SAMPLE_MESSAGES = 2_000

    fun parseLines(
        text: String,
        timestampBaseMillis: Long = System.currentTimeMillis(),
        sourceLabel: String = "Pasted text"
    ): List<SocialMessage> {
        // Read only one item beyond the cap so oversized pasted input cannot
        // allocate an unbounded intermediate list before validation.
        val lines = text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .take(MAX_SAMPLE_MESSAGES + 1)
            .toList()
        require(lines.size <= MAX_SAMPLE_MESSAGES) {
            "A pasted sample can contain at most $MAX_SAMPLE_MESSAGES messages."
        }
        return lines.mapIndexed { index, body ->
            SocialMessage(
                id = index + 1L,
                platform = sourceLabel,
                sender = "You",
                body = body,
                receivedAt = timestampBaseMillis + index,
                conversationKey = "local-pasted-style-sample",
                isOutgoing = true
            )
        }
    }
}
