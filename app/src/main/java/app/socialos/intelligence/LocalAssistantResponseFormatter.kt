package app.socialos.intelligence

/**
 * Applies conservative presentation cleanup to model output and detects severe word-joining.
 *
 * This deliberately does not guess where arbitrary missing spaces belong. When the model
 * produces a severely joined response, the runtime asks it once for a clean rewrite instead.
 */
internal object LocalAssistantResponseFormatter {
    private val rolePrefix = Regex("(?im)^\\s*(?:assistant|model)\\s*:\\s*")
    private val spacesBeforePunctuation = Regex("[ \\t]+([,.;:!?])")
    private val repeatedBlankLines = Regex("\\n{3,}")
    private val bulletPrefix = Regex("(?m)^[ \\t]*[-*][ \\t]+")

    /**
     * LiteRT-LM emits reasoning in Message.channels["thought"], separately from the
     * user-facing Message content. Deliberately accept but never render that channel.
     */
    fun visibleMessage(contentText: String, channels: Map<String, String>): String {
        // Do not log, append, or display channels["thought"]. Only model content is the answer.
        return visibleAnswer(contentText)
    }

    /** Keeps Qwen3 private reasoning blocks out of the user-visible streaming transcript. */
    fun visibleAnswer(raw: String): String {
        val withoutCompleteThoughts = Regex("(?is)<think>.*?</think>").replace(raw, "")
        val openThought = Regex("(?i)<think(?:\\s[^>]*)?>").find(withoutCompleteThoughts)
        var answerOnly = if (openThought != null) withoutCompleteThoughts.substring(0, openThought.range.first) else withoutCompleteThoughts
        if (openThought == null) {
            val marker = "<think>"
            val lower = answerOnly.lowercase()
            val partialMarkerLength = (1 until marker.length).lastOrNull { length ->
                lower.endsWith(marker.take(length))
            } ?: 0
            if (partialMarkerLength > 0) answerOnly = answerOnly.dropLast(partialMarkerLength)
        }
        return Regex("(?i)</?think>").replace(answerOnly, "")
    }

    fun format(raw: String): String {
        var text = visibleAnswer(raw)
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace('\u00a0', ' ')
        text = rolePrefix.replace(text, "")
        text = spacesBeforePunctuation.replace(text, "$1")
        text = bulletPrefix.replace(text, "• ")
        text = Regex("[ \\t]{2,}").replace(text, " ")
        text = Regex("[ \\t]+\\n").replace(text, "\n")
        text = Regex("\\n[ \\t]+").replace(text, "\n")
        text = repeatedBlankLines.replace(text, "\n\n")
        return text.trim()
    }

    fun needsSpacingRepair(raw: String): Boolean {
        val text = visibleAnswer(raw).replace(Regex("https?://\\S+"), " ")
        if (text.contains("```")) return false
        val words = Regex("[\\p{L}\\p{N}]+").findAll(text).map { it.value }.toList()
        val letterCount = words.sumOf { word -> word.count { it.isLetter() } }
        if (letterCount < 70 || words.isEmpty()) return false
        val averageWordLength = letterCount.toDouble() / words.size
        val longestWord = words.maxOf { it.length }
        return (words.size <= 3 && letterCount >= 70) ||
            longestWord >= 40 ||
            (words.size >= 5 && averageWordLength >= 17.0)
    }
}
