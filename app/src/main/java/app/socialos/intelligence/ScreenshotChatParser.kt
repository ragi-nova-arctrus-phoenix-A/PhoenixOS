package app.socialos.intelligence

/** Geometry from on-device OCR. Coordinates use the original screenshot pixel space. */
data class ScreenshotOcrLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerX: Float get() = (left + right) / 2f
    val height: Int get() = (bottom - top).coerceAtLeast(1)
}

enum class ScreenshotMessageSide { INCOMING, OUTGOING, UNCERTAIN }

data class ScreenshotMessageCandidate(
    val text: String,
    val side: ScreenshotMessageSide,
    val top: Int,
    val bottom: Int,
    val confidence: Float
)

data class ScreenshotChatParseResult(
    val isLikelyChat: Boolean,
    val headerCandidate: String?,
    val messages: List<ScreenshotMessageCandidate>,
    val incomingCount: Int,
    val outgoingCount: Int,
    val uncertainCount: Int,
    val confidence: Float,
    val warnings: List<String>
)

/**
 * Conservative screenshot structure parser. It does not claim to identify a person,
 * platform, group membership, or message author with certainty. All proposed sides
 * must be reviewed by the user before import.
 */
object ScreenshotChatParser {
    private val timestampOnly = Regex(
        """^(?:\d{1,2}:\d{2}(?:\s?[APap][Mm])?|\d{1,2}[/-]\d{1,2}(?:[/-]\d{2,4})?)$"""
    )
    private val statusOnly = Regex(
        """^(?:online|last seen.*|typing.*|recording.*|today|yesterday|now|message|search|video call|voice call)$""",
        RegexOption.IGNORE_CASE
    )
    private val groupHints = Regex(
        """\b(group|participants|members|community)\b""",
        RegexOption.IGNORE_CASE
    )

    fun parse(lines: List<ScreenshotOcrLine>, imageWidth: Int, imageHeight: Int): ScreenshotChatParseResult {
        require(imageWidth > 0 && imageHeight > 0)
        val valid = lines.mapNotNull { line ->
            val text = line.text.trim().replace(Regex("\\s+"), " ")
            if (text.isBlank() || line.right <= line.left || line.bottom <= line.top) null
            else line.copy(text = text)
        }.sortedWith(compareBy<ScreenshotOcrLine> { it.top }.thenBy { it.left })

        if (valid.isEmpty()) return emptyResult("No readable text was found.")

        val headerZone = valid.filter { it.top < imageHeight * 0.22f }
        val header = headerZone.firstOrNull {
            !timestampOnly.matches(it.text) && !statusOnly.matches(it.text) && it.text.length in 2..64
        }?.text

        val content = valid.filter { line ->
            line.top >= imageHeight * 0.16f &&
                line.top < imageHeight * 0.90f &&
                !timestampOnly.matches(line.text) &&
                !statusOnly.matches(line.text)
        }

        val medianHeight = content.map { it.height }.sorted().let {
            if (it.isEmpty()) 1 else it[it.size / 2].coerceAtLeast(1)
        }
        val grouped = mutableListOf<MutableList<ScreenshotOcrLine>>()
        content.forEach { line ->
            val previous = grouped.lastOrNull()
            val previousBottom = previous?.maxOfOrNull { it.bottom } ?: Int.MIN_VALUE
            val gap = line.top - previousBottom
            if (previous != null && gap <= (medianHeight * 1.8f).toInt()) {
                previous += line
            } else {
                grouped += mutableListOf(line)
            }
        }

        val messages = grouped.mapNotNull { group ->
            val text = group.sortedBy { it.top }.joinToString(" ") { it.text }.trim()
            if (text.length < 2 || timestampOnly.matches(text) || statusOnly.matches(text)) return@mapNotNull null
            val left = group.minOf { it.left }
            val right = group.maxOf { it.right }
            val center = (left + right) / 2f
            val normalized = center / imageWidth.toFloat()
            val side = when {
                normalized <= 0.43f -> ScreenshotMessageSide.INCOMING
                normalized >= 0.57f -> ScreenshotMessageSide.OUTGOING
                else -> ScreenshotMessageSide.UNCERTAIN
            }
            val confidence = when (side) {
                ScreenshotMessageSide.INCOMING -> ((0.43f - normalized) / 0.25f + 0.55f).coerceIn(0.55f, 0.95f)
                ScreenshotMessageSide.OUTGOING -> ((normalized - 0.57f) / 0.25f + 0.55f).coerceIn(0.55f, 0.95f)
                ScreenshotMessageSide.UNCERTAIN -> 0.35f
            }
            ScreenshotMessageCandidate(
                text = text,
                side = side,
                top = group.minOf { it.top },
                bottom = group.maxOf { it.bottom },
                confidence = confidence
            )
        }

        val incoming = messages.count { it.side == ScreenshotMessageSide.INCOMING }
        val outgoing = messages.count { it.side == ScreenshotMessageSide.OUTGOING }
        val uncertain = messages.size - incoming - outgoing
        val hasAlternatingSides = incoming > 0 && outgoing > 0
        val enoughRows = messages.size >= 3
        val likely = enoughRows && (hasAlternatingSides || uncertain < messages.size)
        val warnings = buildList {
            if (header == null) add("Chat title could not be identified reliably.")
            if (!enoughRows) add("Too few message rows were detected to confidently identify a chat.")
            if (uncertain > 0) add("$uncertain message row(s) have uncertain incoming/outgoing alignment.")
            if (incoming == 0 || outgoing == 0) add("Both sides of the conversation were not clearly detected.")
            add("Message sides and participant identity are suggestions only. Review every row before importing.")
            add("Timestamps are not assigned by this parser; screenshot dates and message times may be unavailable.")
        }
        val confidence = when {
            !likely -> 0.15f
            hasAlternatingSides && header != null -> 0.78f
            else -> 0.52f
        }
        return ScreenshotChatParseResult(
            isLikelyChat = likely,
            headerCandidate = header,
            messages = messages,
            incomingCount = incoming,
            outgoingCount = outgoing,
            uncertainCount = uncertain,
            confidence = confidence,
            warnings = warnings
        )
    }

    private fun emptyResult(warning: String) = ScreenshotChatParseResult(
        isLikelyChat = false,
        headerCandidate = null,
        messages = emptyList(),
        incomingCount = 0,
        outgoingCount = 0,
        uncertainCount = 0,
        confidence = 0f,
        warnings = listOf(warning)
    )
}
