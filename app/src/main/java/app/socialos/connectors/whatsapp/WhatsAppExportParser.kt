package app.socialos.connectors.whatsapp

import java.text.Normalizer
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
    const val MAX_EXPORT_CHARACTERS = 20 * 1024 * 1024
    const val MAX_MESSAGES = 100_000
    const val MAX_MESSAGE_BODY_CHARACTERS = 32_768
    const val MAX_ATTACHMENTS_PER_MESSAGE = 64
    const val MAX_TOTAL_ATTACHMENTS = 10_000
    private const val MAX_SENDER_CHARACTERS = 160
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
        require(exportText.length <= MAX_EXPORT_CHARACTERS) {
            "This WhatsApp text export exceeds the 20-million-character import limit. Split it into smaller exports."
        }
        val normalised = exportText
            .replace('\u00A0', ' ')
            .replace('\u202F', ' ')
            .replace('\u2007', ' ')
            .replace(Regex("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]"), "")
            .removePrefix("\uFEFF")

        val result = mutableListOf<ImportedChatMessage>()
        var currentSender: String? = null
        var currentTimestamp = 0L
        var currentBodyOverflow = false
        val currentBody = StringBuilder()

        fun appendBounded(value: String) {
            if (currentBodyOverflow) return
            if (value.length > MAX_MESSAGE_BODY_CHARACTERS - currentBody.length) {
                currentBodyOverflow = true
                currentBody.clear()
            } else {
                currentBody.append(value)
            }
        }

        fun flush() {
            val sender = currentSender ?: return
            require(!currentBodyOverflow) {
                "A WhatsApp message exceeds the 32,768-character safety limit. Split the export or shorten the message before importing."
            }
            val body = currentBody.toString().trim()
            if (body.isNotEmpty()) {
                require(result.size < MAX_MESSAGES) {
                    "This WhatsApp export contains more than 100,000 messages. Split it into smaller exports."
                }
                result += ImportedChatMessage(sender, body, currentTimestamp)
            }
            currentSender = null
            currentBody.clear()
            currentBodyOverflow = false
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
                        if (sender.isNotBlank() && sender.length <= MAX_SENDER_CHARACTERS) {
                            currentSender = sender
                            currentTimestamp = timestamp
                            appendBounded(body)
                        }
                    }
                } else if (currentSender != null) {
                    appendBounded("\n$line")
                }
            } else if (currentSender != null) {
                appendBounded("\n$line")
            }
        }
        flush()
        var totalAttachments = 0
        // Update the existing bounded list in place rather than allocating a second
        // 100,000-element list while parsing a large export on a low-RAM phone.
        result.indices.forEach { index ->
            val message = result[index]
            val remaining = (MAX_TOTAL_ATTACHMENTS - totalAttachments).coerceAtLeast(0)
            val attachments = if (remaining == 0) emptyList() else {
                extractAttachmentFileNames(message.body, minOf(MAX_ATTACHMENTS_PER_MESSAGE, remaining))
            }
            totalAttachments += attachments.size
            result[index] = message.copy(attachmentFileNames = attachments)
        }
        return result
    }

    private val attachedFilePattern = Regex(
        """([\p{L}\p{M}\p{N}][\p{L}\p{M}\p{N}._ ()-]{0,179}?[.](?:jpe?g|png|webp|gif|mp4|mov|3gp|m4a|mp3|opus|ogg|wav|aac|pdf|docx?|xlsx?|txt|csv|md|json))[ ]*[(]file attached[)]""",
        RegexOption.IGNORE_CASE
    )

    /** Stable message identity across exports that rename only the attached file. */
    internal fun stableMessageBodyForReconciliation(body: String): String =
        attachedFilePattern.replace(Normalizer.normalize(body, Normalizer.Form.NFKC), "[attachment]")

    private fun extractAttachmentFileNames(body: String, limit: Int): List<String> {
        if (limit <= 0) return emptyList()
        val searchable = Normalizer.normalize(body, Normalizer.Form.NFKC)
        return attachedFilePattern.findAll(searchable)
            .map { it.groupValues[1].trim() }
            .distinct()
            .take(limit)
            .toList()
    }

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
