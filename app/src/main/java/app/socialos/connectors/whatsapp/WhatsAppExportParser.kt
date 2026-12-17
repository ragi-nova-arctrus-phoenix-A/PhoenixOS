package app.socialos.connectors.whatsapp

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class ImportedChatMessage(
    val sender: String,
    val body: String,
    val timestampMillis: Long,
    /** Explicit filename marker from the export; media bytes are not included in a .txt export. */
    val attachmentFileNames: List<String> = emptyList()
)

object WhatsAppExportParser {
    const val MAX_ATTACHMENT_REFERENCES_PER_MESSAGE = 64
    const val MAX_ATTACHMENT_REFERENCES_PER_EXPORT = 10_000

    private val messageStart = Regex(
        """^\[?(\d{1,2}[/-]\d{1,2}[/-]\d{2,4},\s*\d{1,2}:\d{2}(?::\d{2})?(?:\s*[AaPp][Mm])?)\]?\s*(?:-\s*|\s+)(.*)$"""
    )

    private val datePatterns = listOf(
        "d/M/yy, h:mm:ss a", "d/M/yy, h:mm a",
        "d/M/yyyy, h:mm:ss a", "d/M/yyyy, h:mm a",
        "d/M/yy, HH:mm:ss", "d/M/yy, HH:mm",
        "d/M/yyyy, HH:mm:ss", "d/M/yyyy, HH:mm",
        "M/d/yy, h:mm:ss a", "M/d/yy, h:mm a",
        "M/d/yyyy, h:mm:ss a", "M/d/yyyy, h:mm a",
        "M/d/yy, HH:mm:ss", "M/d/yy, HH:mm",
        "M/d/yyyy, HH:mm:ss", "M/d/yyyy, HH:mm",
        "d-M-yy, h:mm:ss a", "d-M-yy, h:mm a",
        "d-M-yyyy, h:mm:ss a", "d-M-yyyy, h:mm a",
        "d-M-yy, HH:mm:ss", "d-M-yy, HH:mm",
        "d-M-yyyy, HH:mm:ss", "d-M-yyyy, HH:mm"
    )

    fun parse(exportText: String): List<ImportedChatMessage> {
        val normalised = exportText
            .replace('\u00A0', ' ')
            .replace('\u202F', ' ')
            .replace('\u2007', ' ')
            .replace(Regex("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]"), "")
            .removePrefix("\uFEFF")

        val result = mutableListOf<ImportedChatMessage>()
        var currentSender: String? = null
        var currentTimestamp = 0L
        val currentBody = StringBuilder()

        fun flush() {
            val sender = currentSender ?: return
            val body = currentBody.toString().trim()
            if (body.isNotEmpty()) result += ImportedChatMessage(sender, body, currentTimestamp)
            currentSender = null
            currentBody.clear()
        }

        normalised.lineSequence().forEach { line ->
            val match = messageStart.matchEntire(line)
            if (match != null) {
                val timestamp = parseTimestamp(match.groupValues[1])
                if (timestamp != null) {
                    flush()
                    val payload = match.groupValues[2]
                    val separator = payload.indexOf(':')
                    if (separator > 0) {
                        val sender = payload.substring(0, separator).trim()
                        val body = payload.substring(separator + 1).removePrefix(" ").trimEnd()
                        if (sender.isNotBlank()) {
                            currentSender = sender
                            currentTimestamp = timestamp
                            currentBody.append(body)
                        }
                    }
                } else if (currentSender != null) {
                    currentBody.append('\n').append(line)
                }
            } else if (currentSender != null) {
                currentBody.append('\n').append(line)
            }
        }
        flush()
        var remainingAttachmentReferences = MAX_ATTACHMENT_REFERENCES_PER_EXPORT
        return buildList {
            result.forEach { message ->
                if (remainingAttachmentReferences <= 0) {
                    add(message)
                } else {
                    val names = extractAttachmentFileNames(
                        message.body,
                        minOf(MAX_ATTACHMENT_REFERENCES_PER_MESSAGE, remainingAttachmentReferences)
                    )
                    remainingAttachmentReferences -= names.size
                    add(message.copy(attachmentFileNames = names))
                }
            }
        }
    }

    private val attachedFilePattern = Regex(
        """([\p{L}\p{N}][\p{L}\p{N}._ ()-]{0,179}[.](?:jpe?g|png|webp|gif|mp4|mov|3gp|m4a|mp3|opus|ogg|wav|aac|pdf|docx?|xlsx?|txt|csv|md|json))[ ]*[(]file attached[)]""",
        RegexOption.IGNORE_CASE
    )

    private fun extractAttachmentFileNames(body: String, limit: Int): List<String> =
        attachedFilePattern.findAll(body).map { it.groupValues[1].trim() }.distinct().take(limit).toList()

    private fun parseTimestamp(value: String): Long? {
        val cleaned = value.trim().replace(Regex("\\s+"), " ")
        for (pattern in datePatterns) {
            val format = SimpleDateFormat(pattern, Locale.ENGLISH).apply {
                isLenient = false
                timeZone = TimeZone.getDefault()
            }
            val position = ParsePosition(0)
            val date = format.parse(cleaned, position)
            if (date != null && position.index == cleaned.length) return date.time
        }
        return null
    }
}
