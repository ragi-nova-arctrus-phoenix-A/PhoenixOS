package app.socialos.connectors.meta

import org.json.JSONObject

data class MetaExportMessage(
    val sender: String,
    val body: String,
    val timestampMillis: Long
)

data class MetaExportParseResult(
    val title: String,
    val participants: List<String>,
    val messages: List<MetaExportMessage>,
    val skippedRecordCount: Int
)


/**
 * Infer the Meta source from the export path when it carries an unambiguous platform marker.
 * Individual JSON files without platform metadata remain labelled as a generic Meta export;
 * the user is never asked to guess which platform produced a file.
 */
fun inferMetaExportPlatform(entryPath: String, isZip: Boolean): String {
    val path = entryPath.replace('\\\\', '/').lowercase(java.util.Locale.ROOT)
    return when {
        "instagram" in path -> "Instagram"
        "facebook" in path || "messenger" in path -> "Facebook Messenger"
        isZip && Regex("(^|/)messages/inbox(/|$)").containsMatchIn(path) -> "Facebook Messenger"
        else -> "Meta export"
    }
}

/** Parses a single user-exported Instagram or Facebook Messenger thread JSON file. */
object MetaMessageExportParser {
    const val MAX_JSON_CHARACTERS = 20 * 1024 * 1024
    const val MAX_MESSAGES = 50_000
    private const val MAX_PARTICIPANTS = 100
    private const val MAX_BODY_LENGTH = 32_768

    fun parse(json: String, fallbackTitle: String): MetaExportParseResult {
        require(json.isNotBlank()) { "The selected message export is empty." }
        require(json.length <= MAX_JSON_CHARACTERS) { "This JSON export exceeds the 20 MB import limit." }
        val root = runCatching { JSONObject(json) }.getOrElse {
            throw IllegalArgumentException("This is not a valid Meta message-export JSON file.")
        }
        val records = root.optJSONArray("messages")
            ?: error("This JSON file does not contain a supported messages array.")
        require(records.length() in 1..MAX_MESSAGES) {
            "The export must contain between 1 and 50,000 message records. Split larger exports into smaller files."
        }

        val participants = linkedSetOf<String>()
        root.optJSONArray("participants")?.let { array ->
            require(array.length() <= MAX_PARTICIPANTS) { "This thread contains too many participants to import safely." }
            for (index in 0 until array.length()) {
                val participant = array.optJSONObject(index)
                val name = participant?.opt("name") as? String
                if (!name.isNullOrBlank()) participants += name.trim().take(160)
            }
        }

        val messages = mutableListOf<MetaExportMessage>()
        var skipped = 0
        for (index in 0 until records.length()) {
            val record = records.optJSONObject(index)
            if (record == null) {
                skipped++
                continue
            }
            // Do not coerce arrays, objects or numbers into message text or sender identities.
            val sender = (record.opt("sender_name") as? String)?.trim().orEmpty()
            val body = (record.opt("content") as? String)?.trim().orEmpty()
            val timestamp = parseTimestampMillis(record.opt("timestamp_ms")) ?: -1L
            val unsent = record.opt("is_unsent") == true
            if (unsent || sender.isBlank() || body.isBlank() || timestamp <= 0L || body.length > MAX_BODY_LENGTH) {
                skipped++
                continue
            }
            participants += sender.take(160)
            messages += MetaExportMessage(sender.take(160), body, timestamp)
        }
        require(participants.size <= MAX_PARTICIPANTS) {
            "This thread contains more than 100 distinct participants."
        }
        require(messages.isNotEmpty()) {
            "No supported text messages were found. Attachment-only, unsent and incomplete records are skipped."
        }
        val title = (root.opt("title") as? String).orEmpty()
            .trim().ifBlank { fallbackTitle.trim() }.ifBlank { "Meta conversation" }
        return MetaExportParseResult(
            title = title.take(200),
            participants = participants.toList().sortedBy { it.lowercase() },
            // Preserve repeated rows: timestamp precision may be coarse, and the archive assigns occurrence slots.
            messages = messages.sortedBy { it.timestampMillis },
            skippedRecordCount = skipped
        )
    }

    /**
     * Accept only exact integral epoch-millisecond values. Number.toLong() silently
     * truncates fractional JSON numbers, which can turn malformed export data into
     * apparently valid message timestamps.
     */
    private fun parseTimestampMillis(value: Any?): Long? = when (value) {
        is Number -> runCatching {
            java.math.BigDecimal(value.toString()).longValueExact()
        }.getOrNull()
        is String -> value.toLongOrNull()
        else -> null
    }
}
