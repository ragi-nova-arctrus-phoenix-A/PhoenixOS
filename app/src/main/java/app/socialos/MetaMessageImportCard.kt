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
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import app.socialos.connectors.meta.MetaMessageExportParser
import app.socialos.connectors.meta.MetaExportParseResult
import app.socialos.data.ConversationParticipant
import app.socialos.data.MessageSource
import app.socialos.data.ParticipantAlias
import app.socialos.data.SocialMessage
import app.socialos.data.SourceImport
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.UUID

@Composable
internal fun MetaMessageImportCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var platform by remember { mutableStateOf("Instagram") }
    var selfSender by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Import one or more user-selected Instagram or Facebook Messenger thread JSON files. Files stay on this device.") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true
            var importedMessages = 0
            var importedThreads = 0
            var duplicateFiles = 0
            var failedFiles = 0
            var skippedRecords = 0
            val failures = mutableListOf<String>()
            try {
                uris.forEachIndexed { index, uri ->
                    status = "Importing file ${index + 1} of ${uris.size}…"
                    try {
                        val (filename, raw, parsed) = withContext(Dispatchers.IO) {
                            val filename = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                                if (cursor.moveToFirst()) cursor.getString(0) else null
                            } ?: "messages.json"
                            val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                                val output = java.io.ByteArrayOutputStream()
                                val buffer = ByteArray(8 * 1024)
                                var total = 0
                                while (true) {
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    total += count
                                    require(total <= MetaMessageExportParser.MAX_JSON_CHARACTERS) {
                                        "File $filename exceeds the 20 MB import limit."
                                    }
                                    output.write(buffer, 0, count)
                                }
                                output.toString(Charsets.UTF_8.name())
                            } ?: error("PhoenixOS could not open $filename.")
                            Triple(filename, raw, MetaMessageExportParser.parse(raw, filename.substringBeforeLast('.')))
                        }
                        val saved = saveMetaMessageExport(context, platform, filename, raw, parsed, selfSender.trim())
                        importedMessages += saved.first
                        importedThreads += saved.second
                        if (saved.second == 0) duplicateFiles++
                        skippedRecords += parsed.skippedRecordCount
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        failedFiles++
                        failures += (error.message ?: "Could not import selected file").take(120)
                    }
                }
                val summary = "Imported $importedMessages new message(s) across $importedThreads thread(s)."
                val duplicates = if (duplicateFiles > 0) " $duplicateFiles already-imported/duplicate file(s) ignored." else ""
                val skipped = if (skippedRecords > 0) " $skippedRecords unsupported or incomplete record(s) skipped." else ""
                val failed = if (failedFiles > 0) " $failedFiles file(s) could not be imported: ${failures.take(2).joinToString("; ")}" else ""
                status = summary + duplicates + skipped + failed + " Attachments remain unimported."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                busy = false
            }
        }
    }

    ElevatedCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Import Instagram / Messenger exports", style = MaterialTheme.typography.titleMedium)
            Text("Select one or more thread JSON files from Meta's Download Your Information export. Each file is validated and imported separately, so one bad file will not block the others. Text only; no account connection or live sync.", style = MaterialTheme.typography.bodySmall)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Export platform", style = MaterialTheme.typography.labelMedium)
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Instagram", "Facebook Messenger").forEach { choice ->
                        FilterChip(selected = platform == choice, onClick = { platform = choice }, label = { Text(choice) })
                    }
                }
            }
            OutlinedTextField(
                value = selfSender,
                onValueChange = { selfSender = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Your sender name (optional)") },
                supportingText = { Text("Used only to mark your own exported messages as outgoing.") },
                singleLine = true
            )
            Button(
                onClick = { launcher.launch(arrayOf("application/json", "text/json", "application/octet-stream")) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (busy) "Importing…" else "Choose thread JSON files") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private suspend fun saveMetaMessageExport(
    context: Context,
    platform: String,
    filename: String,
    raw: String,
    parsed: MetaExportParseResult,
    selfSender: String
): Pair<Int, Int> {
    val sourcePlatform = if (platform == "Facebook Messenger") "Facebook Messenger" else "Instagram"
    val sortedParticipants = parsed.participants.sortedBy { it.lowercase() }
    val conversationKey = "${sourcePlatform.lowercase().replace(' ', '-') }:${sha256(parsed.title.lowercase() + "|" + sortedParticipants.joinToString("|"))}"
    val contentHash = sha256(sourcePlatform + "|" + raw)
    return DatabaseAccess.scope.withAccess {
        val db = LocalDatabase.get(context)
        val archive = db.archiveDao()
        val messageDao = db.messageDao()
        var insertedCount = 0
        var importedThreads = 0
        db.withTransaction {
            val now = System.currentTimeMillis()
            val importId = UUID.randomUUID().toString()
            val insertedImport = archive.insertImport(
                SourceImport(
                    importId = importId,
                    platform = sourcePlatform,
                    conversationKey = conversationKey,
                    sourceLabel = filename,
                    contentHash = contentHash,
                    importedAt = now,
                    messageCount = parsed.messages.size
                )
            )
            if (insertedImport != -1L) {
                archive.upsertConversation(
                    conversationKey = conversationKey,
                    platform = sourcePlatform,
                    displayLabel = parsed.title,
                    firstImportedAt = parsed.messages.minOf { it.timestampMillis },
                    lastImportedAt = parsed.messages.maxOf { it.timestampMillis }
                )
                archive.saveAliases(parsed.participants.map { sender ->
                    ParticipantAlias(conversationKey, sender, sender.equals(selfSender, ignoreCase = true), now)
                })
                parsed.messages.forEach { message ->
                    val outgoing = selfSender.isNotBlank() && message.sender.equals(selfSender, ignoreCase = true)
                    val row = SocialMessage(
                        platform = sourcePlatform,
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
                        insertedCount++
                        insertedId
                    }
                    if (messageId != null) archive.linkMessageSource(MessageSource(messageId, importId))
                }
                archive.upsertParticipants(
                    messageDao.senderCounts(conversationKey).map { count ->
                        ConversationParticipant(conversationKey, count.senderLabel, count.messageCount)
                    }
                )
                importedThreads++
            }
        }
        insertedCount to importedThreads
    }
}

private fun sha256(value: String): String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
