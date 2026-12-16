package app.socialos.intelligence

import java.util.Locale
import java.text.Normalizer

/**
 * Parses the three labelled reply options requested by LocalModelPromptBuilder.
 * Unknown, duplicate or incomplete model output is rejected rather than being mislabelled.
 */
object LocalReplyParser {
    private const val MAX_RAW_OUTPUT_CHARS = 12_000
    private val numberedHeadingPrefix = Regex("""^\d+[.)]\s*""")
    private val heading = Regex("""^(NATURAL|FRIENDLY|THOUGHTFUL)\s*[:：-]?\s*(.*)$""", RegexOption.IGNORE_CASE)
    private val unexpectedHeading = Regex("""^[A-Z][A-Z0-9 _-]{1,30}\s*[:：]\s*.*$""")
    private val extraOptionHeading = Regex("""^(?:(?:option|choice)\s*#?\s*(?:\d+|zero|one|two|three|four|five|six|seven|eight|nine|ten|first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth|extra)|(?:first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth)(?:\s+option)?|bonus(?:\s+option)?|extra|alternative(?:\s+\d+)?)\s*(?:[:：-]\s*.*)?$""", RegexOption.IGNORE_CASE)

    fun parse(raw: String): List<ReplyDraft> {
        if (raw.isBlank() || raw.length > MAX_RAW_OUTPUT_CHARS) return emptyList()
        val sections = linkedMapOf<ReplyStyle, StringBuilder>()
        var current: ReplyStyle? = null
        var duplicateHeading = false
        var unexpectedHeadingFound = false

        raw.lineSequence().forEach { line ->
            if (line.trim().startsWith("```") || line.trim().startsWith("~~~")) return@forEach
            val normalized = line.trim()
                .replace("**", "")
                .replace("__", "")
                .replace(numberedHeadingPrefix, "")
                .trimStart('#', '>', '-', '*', ' ')
            val match = heading.matchEntire(normalized)
            if (match != null) {
                val style = when (match.groupValues[1].uppercase(Locale.ROOT)) {
                    "NATURAL" -> ReplyStyle.NATURAL
                    "FRIENDLY" -> ReplyStyle.FRIENDLY
                    "THOUGHTFUL" -> ReplyStyle.THOUGHTFUL
                    else -> null
                }
                if (style != null && sections.containsKey(style)) {
                    duplicateHeading = true
                    current = null
                } else {
                    current = style
                    current?.let { selectedStyle ->
                        sections[selectedStyle] = StringBuilder()
                        match.groupValues[2].trim().takeIf { it.isNotBlank() }?.let { body ->
                            sections.getValue(selectedStyle).append(body)
                        }
                    }
                }
            } else if ((unexpectedHeading.matches(normalized) || extraOptionHeading.matches(normalized))) {
                unexpectedHeadingFound = true
                current = null
            } else if (current != null && line.isNotBlank()) {
                val cleaned = line.trim().removePrefix("- ").removePrefix("* ").trim()
                if (cleaned.isNotBlank()) {
                    current?.let { style ->
                        val target = sections.getValue(style)
                        if (target.isNotEmpty()) target.append(' ')
                        target.append(cleaned)
                    }
                }
            }
        }

        val expected = listOf(ReplyStyle.NATURAL, ReplyStyle.FRIENDLY, ReplyStyle.THOUGHTFUL)
        if (duplicateHeading || unexpectedHeadingFound || sections.keys != expected.toSet()) return emptyList()
        val drafts = expected.mapNotNull { style ->
            sections[style]?.toString()?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.let { ReplyDraft(style, it) }
        }
        if (drafts.size != 3) return emptyList()

        // A model can satisfy the label contract while repeating the same answer
        // with only punctuation or casing changes. Do not present duplicates as
        // three meaningful alternatives.
        val distinctBodies = drafts.map { draft ->
            Normalizer.normalize(draft.text, Normalizer.Form.NFKC)
                .lowercase(Locale.ROOT)
                .replace(Regex("[\\p{P}\\p{Z}\\s\\p{Cf}]+"), "")
        }.distinct()
        if (distinctBodies.size != drafts.size) return emptyList()
        // Both supported reply modes use Latin script: English by default and
        // Hinglish when selected. Do not display a model response that violates
        // that output contract by switching into Devanagari.
        return drafts.takeIf { drafts.none { draft -> containsDevanagari(draft.text) } }.orEmpty()
    }
    internal fun containsDevanagari(value: String): Boolean {
        var index = 0
        while (index < value.length) {
            val codePoint = value.codePointAt(index)
            if (Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.DEVANAGARI) {
                return true
            }
            index += Character.charCount(codePoint)
        }
        return false
    }

}
