package app.socialos.connectors.telegram

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

data class TelegramExportMessage(
    val sender: String,
    val body: String,
    val timestampMillis: Long
)

data class TelegramExportChat(
    val chatId: String,
    val title: String,
    val chatType: String,
    val participants: List<String>,
    val messages: List<TelegramExportMessage>,
    val skippedRecordCount: Int
)

data class TelegramMessageExportParseResult(
    val chats: List<TelegramExportChat>,
    val skippedChatCount: Int,
    val skippedRecordCount: Int
)

/**
 * Parses user-selected Telegram Desktop JSON exports.
 *
 * Supports both a full export (chats.list) and a single chat result.json.
 * Imports text messages only; service events and media-only messages are skipped.
 */
object TelegramMessageExportParser {
    const val MAX_JSON_CHARACTERS = 20 * 1024 * 1024
    const val MAX_CHATS = 1_000
    const val MAX_MESSAGES_TOTAL = 100_000
    private const val MAX_MESSAGES_PER_CHAT = 50_000
    private const val MAX_PARTICIPANTS_PER_CHAT = 100
    private const val MAX_SENDER_LENGTH = 160
    private const val MAX_TITLE_LENGTH = 200
    private const val MAX_BODY_LENGTH = 32_768

    fun parse(json: String, fallbackTitle: String = "Telegram conversation"): TelegramMessageExportParseResult {
        require(json.isNotBlank()) { "The selected Telegram message export is empty." }
        require(json.length <= MAX_JSON_CHARACTERS) {
            "This Telegram JSON export exceeds the 20 MB import limit. Split it into smaller exports."
        }
        val root = runCatching { JSONObject(json) }.getOrElse {
            throw IllegalArgumentException("This is not a valid Telegram Desktop JSON export.")
        }

        val chatArray = root.optJSONObject("chats")?.optJSONArray("list")
        var invalidChatEntries = 0
        val sourceChats = if (chatArray != null) {
            require(chatArray.length() in 1..MAX_CHATS) {
                "The Telegram export must contain between 1 and 1,000 chats. Split larger exports."
            }
            (0 until chatArray.length()).mapNotNull { index ->
                chatArray.optJSONObject(index).also { if (it == null) invalidChatEntries++ }
            }
        } else {
            require(root.optJSONArray("messages") != null) {
                "No Telegram chats.list or single-chat messages array was found."
            }
            listOf(root)
        }

        val parsedChats = mutableListOf<TelegramExportChat>()
        var skippedChats = invalidChatEntries
        var skippedRecordsTotal = 0
        var parsedMessageTotal = 0
        var rawRecordTotal = 0

        sourceChats.forEachIndexed { index, chat ->
            val messagesArray = chat.optJSONArray("messages")
            if (messagesArray == null || messagesArray.length() == 0) {
                skippedChats++
                return@forEachIndexed
            }
            require(messagesArray.length() <= MAX_MESSAGES_PER_CHAT) {
                "A Telegram chat exceeds the 50,000-record per-chat limit. Split the export."
            }
            rawRecordTotal += messagesArray.length()
            require(rawRecordTotal <= MAX_MESSAGES_TOTAL) {
                "This Telegram export exceeds the 100,000-record total limit. Split it into smaller exports."
            }

            val participants = linkedSetOf<String>()
            val messages = mutableListOf<TelegramExportMessage>()
            var skippedInChat = 0
            for (messageIndex in 0 until messagesArray.length()) {
                val record = messagesArray.optJSONObject(messageIndex)
                if (record == null) {
                    skippedInChat++
                    continue
                }
                val type = record.optString("type", "message")
                if (type != "message") {
                    skippedInChat++
                    continue
                }
                val sender = (record.opt("from") as? String)?.trim().orEmpty()
                val body = extractText(record.opt("text")).trim()
                val timestamp = parseTimestampMillis(record.opt("date_unixtime"))
                    ?: parseDate(record.opt("date"))
                if (sender.isBlank() || sender.length > MAX_SENDER_LENGTH ||
                    body.isBlank() || body.length > MAX_BODY_LENGTH || timestamp == null || timestamp <= 0L
                ) {
                    skippedInChat++
                    continue
                }
                participants += sender
                require(participants.size <= MAX_PARTICIPANTS_PER_CHAT) {
                    "Telegram chat contains more than 100 distinct senders."
                }
                messages += TelegramExportMessage(sender, body, timestamp)
            }

            val title = (chat.opt("name") as? String)
                ?.trim()
                .orEmpty()
                .ifBlank { fallbackTitle.trim() }
                .ifBlank { "Telegram conversation ${index + 1}" }
                .take(MAX_TITLE_LENGTH)
            val chatId = scalarId(chat.opt("id"))
                ?: "local-${stableChatKey(title, participants)}"
            val chatType = (chat.opt("type") as? String)?.take(40).orEmpty().ifBlank { "unknown" }

            val distinctMessages = messages
                .distinctBy { Triple(it.timestampMillis, it.sender, it.body) }
                .sortedBy { it.timestampMillis }
            if (distinctMessages.isEmpty()) {
                skippedChats++
                skippedRecordsTotal += skippedInChat
                return@forEachIndexed
            }
            require(participants.size <= MAX_PARTICIPANTS_PER_CHAT) {
                "Telegram chat '$title' contains more than 100 distinct senders."
            }
            parsedChats += TelegramExportChat(
                chatId = chatId,
                title = title,
                chatType = chatType,
                participants = participants.toList().sortedBy { it.lowercase() },
                messages = distinctMessages,
                skippedRecordCount = skippedInChat + (messages.size - distinctMessages.size)
            )
            parsedMessageTotal += distinctMessages.size
            skippedRecordsTotal += skippedInChat + (messages.size - distinctMessages.size)
        }

        require(parsedChats.isNotEmpty()) {
            "No supported Telegram text messages were found. Service events, media-only messages and incomplete rows are skipped."
        }
        return TelegramMessageExportParseResult(parsedChats, skippedChats, skippedRecordsTotal)
    }

    private fun extractText(value: Any?): String = when (value) {
        is String -> value
        is JSONArray -> buildString {
            for (index in 0 until value.length()) {
                when (val part = value.opt(index)) {
                    is String -> append(part)
                    is JSONObject -> (part.opt("text") as? String)?.let(::append)
                }
            }
        }
        else -> ""
    }

    private fun parseTimestampMillis(value: Any?): Long? {
        val seconds = when (value) {
            is Number -> runCatching { java.math.BigDecimal(value.toString()).longValueExact() }.getOrNull()
            is String -> value.toLongOrNull()
            else -> null
        } ?: return null
        return runCatching { Math.multiplyExact(seconds, 1_000L) }.getOrNull()
    }

    private fun parseDate(value: Any?): Long? {
        val date = value as? String ?: return null
        return runCatching { Instant.parse(date).toEpochMilli() }.getOrNull()
            ?: runCatching {
                LocalDateTime.parse(date).toInstant(ZoneOffset.UTC).toEpochMilli()
            }.getOrNull()
    }

    private fun scalarId(value: Any?): String? = when (value) {
        is String -> value.trim().takeIf { it.isNotBlank() && it.length <= 80 }
        is Number -> runCatching { java.math.BigDecimal(value.toString()).toBigIntegerExact().toString() }.getOrNull()
        else -> null
    }

    private fun stableChatKey(title: String, participants: Set<String>): String =
        UUID.nameUUIDFromBytes(
            (title.lowercase() + "|" + participants.map { it.lowercase() }.sorted().joinToString("|"))
                .toByteArray(Charsets.UTF_8)
        ).toString()
}
