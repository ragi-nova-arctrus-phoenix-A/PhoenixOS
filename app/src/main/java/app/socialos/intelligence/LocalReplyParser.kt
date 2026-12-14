package app.socialos.intelligence

/**
 * Parses the three labelled reply options requested by LocalModelPromptBuilder.
 * Unknown or incomplete model output is rejected rather than being mislabelled.
 */
object LocalReplyParser {
    private val heading = Regex("""^(NATURAL|FRIENDLY|THOUGHTFUL)\\s*[:：-]?\\s*(.*)$""", RegexOption.IGNORE_CASE)

    fun parse(raw: String): List<ReplyDraft> {
        if (raw.isBlank()) return emptyList()
        val sections = linkedMapOf<ReplyStyle, StringBuilder>()
        var current: ReplyStyle? = null

        raw.lineSequence().forEach { line ->
            val normalized = line.trim()
                .replace("**", "")
                .replace("__", "")
                .replace(Regex("""^\\d+[.)]\\s*"""), "")
                .trimStart('#', '>', '-', '*', ' ')
            val match = heading.matchEntire(normalized)
            if (match != null) {
                current = when (match.groupValues[1].uppercase()) {
                    "NATURAL" -> ReplyStyle.NATURAL
                    "FRIENDLY" -> ReplyStyle.FRIENDLY
                    "THOUGHTFUL" -> ReplyStyle.THOUGHTFUL
                    else -> null
                }
                current?.let { style ->
                    sections.putIfAbsent(style, StringBuilder())
                    match.groupValues[2].trim().takeIf { it.isNotBlank() }?.let { body ->
                        val target = sections.getValue(style)
                        if (target.isNotEmpty()) target.append(' ')
                        target.append(body)
                    }
                }
            } else if (current != null && line.isNotBlank()) {
                val cleaned = line.trim().removePrefix("- ").removePrefix("* ").trim()
                if (cleaned.isNotBlank()) {
                    val target = sections.getValue(current!!)
                    if (target.isNotEmpty()) target.append(' ')
                    target.append(cleaned)
                }
            }
        }

        val expected = listOf(ReplyStyle.NATURAL, ReplyStyle.FRIENDLY, ReplyStyle.THOUGHTFUL)
        if (sections.keys != expected.toSet()) return emptyList()
        return expected.mapNotNull { style ->
            sections[style]?.toString()?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.let { ReplyDraft(style, it) }
        }.takeIf { it.size == 3 }.orEmpty()
    }
}
