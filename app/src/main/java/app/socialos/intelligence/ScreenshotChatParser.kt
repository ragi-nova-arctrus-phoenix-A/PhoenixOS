package app.socialos.intelligence

import java.text.Normalizer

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
            line.top >= imageHeight * 0.08f &&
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
            val sharesBubbleColumn = previous?.let { group ->
                val groupLeft = group.minOf { it.left }
                val groupRight = group.maxOf { it.right }
                val overlap = (minOf(groupRight, line.right) - maxOf(groupLeft, line.left)).coerceAtLeast(0)
                val narrowerWidth = minOf(groupRight - groupLeft, line.right - line.left).coerceAtLeast(1)
                overlap.toFloat() / narrowerWidth >= 0.25f
            } ?: false
            // Nearby OCR lines belong to the same wrapped bubble only when their
            // horizontal spans overlap. Without this check, two side-by-side bubbles
            // with overlapping vertical bounds can be merged into one uncertain row.
            if (previous != null &&
                gap <= (medianHeight * 0.6f).toInt() &&
                sharesBubbleColumn
            ) {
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
        val likely = enoughRows && (hasAlternatingSides || header != null)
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

/** User-reviewed text and side assignment shown in the import confirmation UI. */
data class ScreenshotReviewedMessage(
    val text: String,
    val side: ScreenshotMessageSide
)

data class ScreenshotImportedMessage(
    val senderLabel: String,
    val body: String,
    val isOutgoing: Boolean
)

/** Converts reviewed bubble sides into conservative archive sender labels. */
object ScreenshotChatImportMapper {
    fun map(
        messages: List<ScreenshotReviewedMessage>,
        chatKind: String,
        incomingSenderLabel: String
    ): List<ScreenshotImportedMessage> {
        require(chatKind == "one_to_one" || chatKind == "group")
        require(incomingSenderLabel.isNotBlank())
        val cleaned = messages.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotBlank() }
        require(cleaned.size >= 2)
        require(cleaned.none { it.side == ScreenshotMessageSide.UNCERTAIN }) {
            "Resolve every uncertain message side before importing."
        }
        return cleaned.map { message ->
            val outgoing = message.side == ScreenshotMessageSide.OUTGOING
            ScreenshotImportedMessage(
                senderLabel = if (outgoing) "You" else incomingSenderLabel,
                body = message.text,
                isOutgoing = outgoing
            )
        }
    }
}


/** Result of stitching screenshots that the user has already placed in chronological order. */
data class ScreenshotSequenceResult(
    val messages: List<ScreenshotReviewedMessage>,
    val removedOverlapRows: Int,
    val warnings: List<String>
)

/**
 * Joins reviewed pages without guessing chronology. Only exact, ordered overlaps of at
 * least two adjacent rows are removed; a single repeated "OK" is never enough evidence.
 */
object ScreenshotChatSequenceStitcher {
    fun stitch(orderedPages: List<List<ScreenshotReviewedMessage>>): ScreenshotSequenceResult {
        require(orderedPages.isNotEmpty()) { "Choose at least one screenshot page." }
        val output = mutableListOf<ScreenshotReviewedMessage>()
        var removed = 0
        val warnings = mutableListOf<String>()
        orderedPages.forEachIndexed { pageIndex, rawPage ->
            val page = rawPage.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotBlank() }
            if (page.isEmpty()) {
                warnings += "Page ${pageIndex + 1} contained no reviewed messages."
                return@forEachIndexed
            }
            if (pageIndex == 0 || output.isEmpty()) {
                output += page
                return@forEachIndexed
            }
            val overlap = longestReliableOverlap(output, page)
            if (overlap >= 2) {
                output += page.drop(overlap)
                removed += overlap
            } else {
                if (page.firstOrNull()?.let { next ->
                        output.takeLast(1).any { sameRow(it, next) }
                    } == true) {
                    warnings += "Page ${pageIndex + 1} has a one-row boundary match; it was kept to avoid deleting a legitimate repeated message."
                }
                output += page
            }
        }
        if (orderedPages.size > 1) {
            warnings += "Screenshot order is taken from the order you selected; verify the stitched chronology."
            warnings += "Only exact overlaps of two or more adjacent reviewed rows were removed."
        }
        return ScreenshotSequenceResult(output, removed, warnings.distinct())
    }

    private fun longestReliableOverlap(
        existing: List<ScreenshotReviewedMessage>,
        next: List<ScreenshotReviewedMessage>
    ): Int {
        val max = minOf(existing.size, next.size)
        for (count in max downTo 2) {
            val suffix = existing.takeLast(count)
            val prefix = next.take(count)
            if (suffix.indices.all { sameRow(suffix[it], prefix[it]) }) return count
        }
        return 0
    }

    private fun sameRow(a: ScreenshotReviewedMessage, b: ScreenshotReviewedMessage): Boolean =
        normalize(a.text) == normalize(b.text) && a.side == b.side

    private fun normalize(value: String): String =
        // Preserve punctuation and case: removing them can turn distinct short replies
        // (for example, "No!" and "No?") into a false overlap and silently drop a row.
        // NFC also makes canonically equivalent Unicode OCR output compare consistently.
        Normalizer.normalize(value.trim().replace(Regex("\\s+"), " "), Normalizer.Form.NFC)
}


/** Small, deterministic edit operation for correcting chronology after OCR review. */
object ScreenshotChatSequenceEditor {
    fun move(
        messages: List<ScreenshotReviewedMessage>,
        fromIndex: Int,
        offset: Int
    ): List<ScreenshotReviewedMessage> {
        require(offset == -1 || offset == 1) { "Move offset must be -1 or 1." }
        if (fromIndex !in messages.indices) return messages
        val destination = fromIndex + offset
        if (destination !in messages.indices) return messages
        return messages.toMutableList().also { rows ->
            val moving = rows.removeAt(fromIndex)
            rows.add(destination, moving)
        }
    }

    /** Removes one reviewed OCR row; invalid indices leave the original list unchanged. */
    fun remove(
        messages: List<ScreenshotReviewedMessage>,
        index: Int
    ): List<ScreenshotReviewedMessage> {
        if (index !in messages.indices) return messages
        return messages.toMutableList().also { rows -> rows.removeAt(index) }
    }
}

/** Deterministic adjacent-page ordering; invalid moves leave the list unchanged. */
object ScreenshotPageOrderEditor {
    fun <T> move(pages: List<T>, fromIndex: Int, offset: Int): List<T> {
        require(offset == -1 || offset == 1) { "Move offset must be -1 or 1." }
        if (fromIndex !in pages.indices) return pages
        val destination = fromIndex + offset
        if (destination !in pages.indices) return pages
        return pages.toMutableList().also { ordered ->
            val moving = ordered.removeAt(fromIndex)
            ordered.add(destination, moving)
        }
    }
}

