package app.socialos

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import app.socialos.connectors.telegram.TelegramMessageExportChat
import app.socialos.connectors.telegram.TelegramMessageExportParser
import app.socialos.data.ConversationParticipant
import app.socialos.data.MessageSource
import app.socialos.data.ParticipantAlias
import app.socialos.data.SocialMessage
import app.socialos.data.SourceImport
import app.socialos.intelligence.ConversationMemoryWorkQueue
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.text.Normalizer
import java.util.UUID

private data class TelegramMessageSaveResult(
    val insertedMessages: Int,
    val importedChats: Int,
    val conversationKeys: Set<String>
)

@Composable
internal fun TelegramMessageImportCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember {
        mutableStateOf(
            "Import a Telegram Desktop result.json file. Full exports and individual chat JSON exports are supported; text messages only."
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null && !busy) scope.launch {
            busy = true
            status = "Reading and validating Telegram export locally…"
            try {
                val (filename, rawJson) = withContext(Dispatchers.IO) {
                    val name = context.contentResolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    } ?: "result.json"
                    val json = context.contentResolver.openInputStream(uri)?.use { input ->
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8 * 1024)
                        var total = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= TelegramMessageExportParser.MAX_JSON_CHARACTERS) {
                                "This Telegram JSON export exceeds the 20 MB import limit. Split it into smaller exports."
                            }
                            output.write(buffer, 0, count)
                        }
                        output.toString(Charsets.UTF_8.name())
                    } ?: error("PhoenixOS could not open the selected Telegram JSON export.")
                    name to json
                }
                val parsed = withContext(Dispatchers.Default) {
                    TelegramMessageExportParser.parse(rawJson, filename.substringBeforeLast('.'))
                }
                val saved = saveTelegramMessageExport(context, filename, rawJson, parsed.chats)
                if (saved.conversationKeys.isNotEmpty()) {
                    scope.launch(Dispatchers.IO) {
                        saved.conversationKeys.forEach { conversationKey ->
                            runCatchingCancellable {
                                ConversationMemoryWorkQueue.enqueueAndDrain(
                                    context.applicationContext,
                                    listOf(conversationKey)
                                )
                            }
                        }
                    }
                }
                status = "Imported ${saved.insertedMessages} new text message(s) across ${saved.importedChats} chat(s). ${parsed.skippedRecordCount} unsupported or incomplete record(s) skipped; ${parsed.skippedChatCount} empty chat(s) skipped. Media, service events, live sync and sending are not imported or enabled."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                status = error.message ?: "Could not import this Telegram export."
            } finally {
                busy = false
            }
        }
    }

    AuroraGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Import Telegram chats", style = MaterialTheme.typography.titleMedium)
            Text(
                "In Telegram Desktop, export your data as machine-readable JSON and select result.json. PhoenixOS accepts a full export containing chats.list or an individual chat JSON export. Only text messages are imported; photos, files, voice notes, service events, live updates and sending are not supported. No Telegram account connection is used.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = { launcher.launch(arrayOf("application/json", "text/json", "application/octet-stream")) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (busy) "Importing…" else "Choose Telegram JSON export") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private suspend fun saveTelegramMessageExport(
    context: Context,
    sourceName: String,
    rawJson: String,
    chats: List<TelegramMessageExportChat>
): TelegramMessageSaveResult {
    return DatabaseAccess.scope.withAccess {
        val db = LocalDatabase.get(context)
        val archive = db.archiveDao()
        val messageDao = db.messageDao()
        var insertedTotal = 0
        var importedChats = 0
        val conversationKeys = linkedSetOf<String>()
        db.withTransaction {
            val now = System.currentTimeMillis()
            val savedIdentity = archive.identity()
            val selfLabel = savedIdentity?.preferredName?.let(::normaliseIdentityLabel).orEmpty()
            chats.forEach { chat ->
                val conversationKey = "telegram:${chat.chatId}"
                conversationKeys += conversationKey
                val contentHash = sha256("Telegram|$conversationKey|$rawJson")
                val importId = UUID.randomUUID().toString()
                val insertedImport = archive.insertImport(
                    SourceImport(
                        importId = importId,
                        platform = "Telegram",
                        conversationKey = conversationKey,
                        sourceLabel = sourceName,
                        contentHash = contentHash,
                        importedAt = now,
                        messageCount = chat.messages.size
                    )
                )
                if (insertedImport == -1L) return@forEach

                archive.upsertConversation(
                    conversationKey = conversationKey,
                    platform = "Telegram",
                    displayLabel = chat.title,
                    firstImportedAt = chat.messages.minOf { it.timestampMillis },
                    lastImportedAt = chat.messages.maxOf { it.timestampMillis }
                )
                archive.saveAliases(chat.participants.map { sender ->
                    ParticipantAlias(
                        conversationKey = conversationKey,
                        senderLabel = sender,
                        isSelf = selfLabel.isNotBlank() && normaliseIdentityLabel(sender) == selfLabel,
                        confirmedAt = now
                    )
                })
                chat.messages.forEach { message ->
                    val outgoing = selfLabel.isNotBlank() && normaliseIdentityLabel(message.sender) == selfLabel
                    val row = SocialMessage(
                        platform = "Telegram",
                        sender = message.sender,
                        body = message.body,
                        receivedAt = message.timestampMillis,
                        conversationKey = conversationKey,
                        isOutgoing = outgoing
                    )
                    val insertedId = messageDao.insert(row)
                    val messageId = if (insertedId == -1L) {
                        messageDao.findId(conversationKey, message.timestampMillis, message.sender, message.body)
                    } else {
                        insertedTotal++
                        insertedId
                    }
                    if (messageId != null) archive.linkMessageSource(MessageSource(messageId, importId))
                }
                archive.upsertParticipants(
                    messageDao.senderCounts(conversationKey).map { count ->
                        ConversationParticipant(conversationKey, count.senderLabel, count.messageCount)
                    }
                )
                importedChats++
            }
        }
        TelegramMessageSaveResult(insertedTotal, importedChats, conversationKeys)
    }
}

private fun normaliseIdentityLabel(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKC)
        .trim()
        .replace(Regex("\\s+"), " ")
        .lowercase()

private fun sha256(value: String): String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
