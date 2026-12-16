package app.socialos.intelligence

import app.socialos.data.SocialMessage

/** Converts user-selected plain text lines into an in-memory sample without archiving them. */
object WritingStyleSampleParser {
    const val MAX_SAMPLE_MESSAGES = 2_000
    const val MAX_MESSAGE_CHARACTERS = 10_000

    fun parseLines(
        text: String,
        timestampBaseMillis: Long = System.currentTimeMillis(),
        sourceLabel: String = "Pasted text"
    ): List<SocialMessage> {
        require(sourceLabel.isNotBlank()) { "A sample source label cannot be blank." }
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
        require(lines.all { it.length <= MAX_MESSAGE_CHARACTERS }) {
            "Each sample message must be $MAX_MESSAGE_CHARACTERS characters or fewer."
        }
        // Fail explicitly rather than allowing a timestamp to wrap around at Long.MAX_VALUE.
        require(timestampBaseMillis <= Long.MAX_VALUE - (lines.size - 1L).coerceAtLeast(0L)) {
            "The sample timestamp range is outside the supported limit."
        }
        return lines.mapIndexed { index, body ->
            SocialMessage(
                id = index + 1L,
                platform = sourceLabel.trim(),
                sender = "You",
                body = body,
                receivedAt = timestampBaseMillis + index,
                conversationKey = "local-pasted-style-sample",
                isOutgoing = true
            )
        }
    }
}
