package app.socialos

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import app.socialos.connectors.telegram.TelegramExportChat
import app.socialos.connectors.telegram.TelegramMessageExportParser
import app.socialos.data.ConversationParticipant
import app.socialos.data.MessageSource
import app.socialos.data.ParticipantAlias
import app.socialos.data.SocialMessage
import app.socialos.data.SourceImport
import app.socialos.data.UserIdentity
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

private data class TelegramSenderCandidate(val label: String, val messageCount: Int)

private data class TelegramImportPreview(
    val uri: Uri,
    val filename: String,
    val sourceHash: String,
    val chatCount: Int,
    val messageCount: Int,
    val skippedChatCount: Int,
    val skippedRecordCount: Int,
    val senders: List<TelegramSenderCandidate>,
    val savedIdentityName: String?
)

private data class TelegramMessageSaveResult(
    val insertedMessages: Int,
    val importedChats: Int,
    val duplicateChats: Int,
    val conversationKeys: Set<String>
)

@Composable
internal fun TelegramMessageImportCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<TelegramImportPreview?>(null) }
    var selfSender by remember { mutableStateOf("") }
    var preferredName by remember { mutableStateOf("") }
    var senderMenuExpanded by remember { mutableStateOf(false) }
    var status by remember {
        mutableStateOf(
            "Import a Telegram Desktop result.json file. Full exports and individual chat JSON exports are supported; text messages only."
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null && !busy) scope.launch {
            busy = true
            preview = null
            status = "Reading and validating Telegram export locally…"
            try {
                val (filename, rawJson) = withContext(Dispatchers.IO) { readTelegramJson(context, uri) }
                val parsed = withContext(Dispatchers.Default) {
                    TelegramMessageExportParser.parse(rawJson, filename.substringBeforeLast('.'))
                }
                val savedIdentity = DatabaseAccess.scope.withAccess {
                    LocalDatabase.get(context).archiveDao().identity()
                }
                val senders = parsed.chats
                    .flatMap { it.messages }
                    .groupingBy { it.sender }
                    .eachCount()
                    .map { TelegramSenderCandidate(it.key, it.value) }
                    .sortedWith(compareByDescending<TelegramSenderCandidate> { it.messageCount }.thenBy { it.label.lowercase() })
                val exactSavedMatch = savedIdentity?.preferredName?.let { saved ->
                    senders.singleOrNull { normaliseTelegramLabel(it.label) == normaliseTelegramLabel(saved) }?.label
                }
                preview = TelegramImportPreview(
                    uri = uri,
                    filename = filename,
                    sourceHash = sha256Telegram(rawJson),
                    chatCount = parsed.chats.size,
                    messageCount = parsed.chats.sumOf { it.messages.size },
                    skippedChatCount = parsed.skippedChatCount,
                    skippedRecordCount = parsed.skippedRecordCount,
                    senders = senders,
                    savedIdentityName = savedIdentity?.preferredName
                )
                selfSender = exactSavedMatch.orEmpty()
                preferredName = savedIdentity?.preferredName.orEmpty()
                senderMenuExpanded = false
                status = if (exactSavedMatch != null) {
                    "Your saved identity matches an exact sender label. Review it before importing."
                } else {
                    "Choose the sender label that represents you. PhoenixOS will not guess from message volume or group membership."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                status = error.message ?: "Could not read this Telegram export."
            } finally {
                busy = false
            }
        }
    }

    AuroraGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp)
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
            ) { Text(if (busy) "Reading…" else if (preview == null) "Choose Telegram JSON export" else "Choose a different export") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            preview?.let { current ->
                androidx.compose.material3.HorizontalDivider()
                Text(
                    "${current.filename} · ${current.chatCount} chat(s) · ${current.messageCount} text message(s)",
                    style = MaterialTheme.typography.labelLarge
                )
                if (current.savedIdentityName == null) {
                    Text("Set your identity once", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = preferredName,
                        onValueChange = { preferredName = it.take(160) },
                        label = { Text("Your preferred name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text("Saved identity: ${current.savedIdentityName}", style = MaterialTheme.typography.bodySmall)
                }
                Text("Choose the sender label that represents you", style = MaterialTheme.typography.titleSmall)
                Box(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = selfSender,
                        onValueChange = {
                            selfSender = it
                            senderMenuExpanded = true
                        },
                        label = { Text("Your Telegram sender label") },
                        placeholder = { Text("Choose from imported names") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(
                        expanded = senderMenuExpanded,
                        onDismissRequest = { senderMenuExpanded = false }
                    ) {
                        current.senders
                            .filter { selfSender.isBlank() || it.label.contains(selfSender, ignoreCase = true) }
                            .take(20)
                            .forEach { candidate ->
                                DropdownMenuItem(
                                    text = { Text("${candidate.label} · ${candidate.messageCount} messages") },
                                    onClick = {
                                        selfSender = candidate.label
                                        senderMenuExpanded = false
                                    }
                                )
                            }
                    }
                }
                Text(
                    "The sender is matched by its exact exported label. Message counts are shown only to help locate a label; they are not used to infer identity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        if (busy) return@Button
                        val selected = current
                        scope.launch {
                            busy = true
                            status = "Re-reading and importing Telegram chats locally…"
                            try {
                                val rawJson = withContext(Dispatchers.IO) {
                                    readTelegramJson(context, selected.uri).second
                                }
                                require(sha256Telegram(rawJson) == selected.sourceHash) {
                                    "The selected Telegram file changed after preview. Please select it again."
                                }
                                val parsed = withContext(Dispatchers.Default) {
                                    TelegramMessageExportParser.parse(rawJson, selected.filename.substringBeforeLast('.'))
                                }
                                val saved = saveTelegramMessageExport(
                                    context = context,
                                    sourceName = selected.filename,
                                    sourceHash = selected.sourceHash,
                                    chats = parsed.chats,
                                    selectedSelf = selfSender,
                                    preferredName = preferredName.trim()
                                )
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
                                status = "Imported ${saved.insertedMessages} new text message(s) across ${saved.importedChats} chat(s). ${saved.duplicateChats} unchanged chat import(s) were already recorded. ${parsed.skippedRecordCount} unsupported or incomplete record(s) and ${parsed.skippedChatCount} empty chat(s) were skipped. Media, service events, live sync and sending remain unavailable."
                                preview = null
                                selfSender = ""
                                senderMenuExpanded = false
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                status = error.message ?: "Could not import this Telegram export."
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = !busy &&
                        current.senders.any { it.label == selfSender } &&
                        (current.savedIdentityName != null || preferredName.isNotBlank()),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (busy) "Importing…" else "Confirm identity and import chats") }
                TextButton(
                    onClick = {
                        preview = null
                        selfSender = ""
                        senderMenuExpanded = false
                        status = "Telegram import cancelled. No chat data was added."
                    },
                    enabled = !busy
                ) { Text("Cancel") }
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun readTelegramJson(context: Context, uri: Uri): Pair<String, String> {
    val filename = context.contentResolver.query(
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
    return filename to json
}

private suspend fun saveTelegramMessageExport(
    context: Context,
    sourceName: String,
    sourceHash: String,
    chats: List<TelegramExportChat>,
    selectedSelf: String,
    preferredName: String
): TelegramMessageSaveResult {
    require(selectedSelf.isNotBlank()) { "Choose the sender label that represents you." }
    require(chats.any { chat -> chat.participants.contains(selectedSelf) }) {
        "The selected sender label is not present in this export."
    }

    return DatabaseAccess.scope.withAccess {
        val db = LocalDatabase.get(context)
        val archive = db.archiveDao()
        val messageDao = db.messageDao()
        val savedIdentity = archive.identity()
        if (savedIdentity == null) {
            require(preferredName.isNotBlank()) { "Enter the name PhoenixOS should use for you." }
            db.withTransaction {
                if (archive.identity() == null) {
                    val now = System.currentTimeMillis()
                    archive.saveIdentity(
                        UserIdentity(
                            preferredName = preferredName,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
            }
        }

        var insertedTotal = 0
        var importedChats = 0
        var duplicateChats = 0
        val conversationKeys = linkedSetOf<String>()
        chats.forEach { chat ->
            val conversationKey = "telegram:${chat.chatId}"
            conversationKeys += conversationKey
            db.withTransaction {
                val now = System.currentTimeMillis()
                val previousSelfLabels = archive.aliasesForConversation(conversationKey)
                    .filter { it.isSelf }
                    .map { it.senderLabel }
                val effectiveSelf = if (selectedSelf in chat.participants) {
                    selectedSelf
                } else {
                    previousSelfLabels.singleOrNull()
                }
                previousSelfLabels.filter { it != effectiveSelf }.forEach { oldSelf ->
                    messageDao.markSenderIncoming(conversationKey, oldSelf)
                }
                effectiveSelf?.let { messageDao.markSenderOutgoing(conversationKey, it) }
                val aliasesToSave = (chat.participants + previousSelfLabels).distinct().map { sender ->
                    ParticipantAlias(
                        conversationKey = conversationKey,
                        senderLabel = sender,
                        isSelf = sender == effectiveSelf,
                        confirmedAt = now
                    )
                }
                archive.saveAliases(aliasesToSave)

                val contentHash = sha256Telegram("Telegram|$conversationKey|$sourceHash|$selectedSelf")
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
                if (insertedImport == -1L) {
                    duplicateChats++
                    return@withTransaction
                }
                archive.upsertConversation(
                    conversationKey = conversationKey,
                    platform = "Telegram",
                    displayLabel = chat.title,
                    firstImportedAt = chat.messages.minOf { it.timestampMillis },
                    lastImportedAt = chat.messages.maxOf { it.timestampMillis }
                )
                chat.messages.forEach { message ->
                    val outgoing = message.sender == effectiveSelf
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
        TelegramMessageSaveResult(insertedTotal, importedChats, duplicateChats, conversationKeys)
    }
}

private fun normaliseTelegramLabel(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKC)
        .trim()
        .replace(Regex("\\s+"), " ")
        .lowercase()

private fun sha256Telegram(value: String): String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
