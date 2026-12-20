package app.socialos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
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
import app.socialos.intelligence.ConversationMemoryWorkQueue
import app.socialos.connectors.meta.MetaConversationIdentityPolicy
import app.socialos.connectors.meta.MetaSelfIdentityPolicy
import app.socialos.connectors.meta.MetaExportZipReader
import app.socialos.connectors.meta.MetaExportZipThread
import app.socialos.connectors.meta.MetaExportParseResult
import app.socialos.data.ConversationParticipant
import app.socialos.data.MessageSource
import app.socialos.data.ParticipantAlias
import app.socialos.data.SocialMessage
import app.socialos.data.MessageOccurrenceTracker
import app.socialos.data.SourceImport
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.UUID

private data class MetaMessageSaveResult(
    val insertedMessages: Int,
    val importedThreads: Int,
    val conversationKey: String
)

@Composable
internal fun MetaMessageImportCard(onConversationsImported: (Set<String>) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var platform by remember { mutableStateOf("Instagram") }
    var selfSender by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Import individual Instagram or Messenger thread JSON files, or a Meta export ZIP. ZIP processing extracts only inbox thread JSON in memory. Files stay on this device.") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true
            var importedMessages = 0
            var importedThreads = 0
            val importedConversationKeys = linkedSetOf<String>()
            var duplicateFiles = 0
            var failedFiles = 0
            var skippedRecords = 0
            val failures = mutableListOf<String>()
            try {
                uris.forEachIndexed { index, uri ->
                    status = "Importing file ${index + 1} of ${uris.size}…"
                    try {
                        val (filename, threadFiles) = withContext(Dispatchers.IO) {
                            val filename = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                                if (cursor.moveToFirst()) cursor.getString(0) else null
                            } ?: "messages.json"
                            val isZip = filename.endsWith(".zip", ignoreCase = true)
                            val limit = if (isZip) MetaExportZipReader.MAX_ARCHIVE_BYTES else MetaMessageExportParser.MAX_JSON_CHARACTERS
                            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                                val output = java.io.ByteArrayOutputStream()
                                val buffer = ByteArray(8 * 1024)
                                var total = 0
                                while (true) {
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    total += count
                                    require(total <= limit) {
                                        if (isZip) "ZIP file $filename exceeds the 50 MB import limit."
                                        else "File $filename exceeds the 20 MB import limit."
                                    }
                                    output.write(buffer, 0, count)
                                }
                                output.toByteArray()
                            } ?: error("PhoenixOS could not open $filename.")
                            val threadFiles = if (isZip) {
                                MetaExportZipReader.extractThreads(bytes)
                            } else {
                                listOf(MetaExportZipThread(filename, bytes.toString(Charsets.UTF_8)))
                            }
                            filename to threadFiles
                        }
                        threadFiles.forEach { threadFile ->
                            status = "Importing ${threadFile.entryPath.substringAfterLast('/')} from $filename…"
                            val fallbackTitle = if (filename.endsWith(".zip", ignoreCase = true)) {
                                threadFile.entryPath.substringBeforeLast('/').substringAfterLast('/')
                            } else {
                                threadFile.entryPath.substringBeforeLast('.')
                            }
                            val parsedResult = runCatching {
                                MetaMessageExportParser.parse(threadFile.json, fallbackTitle)
                            }
                            val parsed = parsedResult.getOrElse { error ->
                                failedFiles++
                                failures += (error.message ?: "Unsupported thread file").take(120)
                                return@forEach
                            }
                            val sourceLabel = if (filename.endsWith(".zip", ignoreCase = true)) {
                                "$filename · ${threadFile.entryPath}"
                            } else filename
                            val threadIdentity = if (filename.endsWith(".zip", ignoreCase = true)) "meta-export-entry:${threadFile.entryPath}" else uri.toString()
                            val saved = saveMetaMessageExport(context, platform, sourceLabel, threadIdentity, threadFile.json, parsed, selfSender.trim())
                            importedMessages += saved.insertedMessages
                            importedThreads += saved.importedThreads
                            importedConversationKeys += saved.conversationKey
                            if (saved.importedThreads == 0) duplicateFiles++
                            skippedRecords += parsed.skippedRecordCount
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        failedFiles++
                        failures += (error.message ?: "Could not import selected file").take(120)
                    }
                }
                // Resume local archive indexing for every imported thread, including exact re-imports.
                if (importedConversationKeys.isNotEmpty()) {
                    onConversationsImported(importedConversationKeys)
                    scope.launch(Dispatchers.IO) {
                        importedConversationKeys.forEach { conversationKey ->
                            runCatchingCancellable {
                                ConversationMemoryWorkQueue.enqueueAndDrain(context.applicationContext, listOf(conversationKey))
                            }
                        }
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

    AuroraGlassSurface(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Import Instagram / Messenger exports", style = MaterialTheme.typography.titleMedium)
            Text("Select individual thread JSON files or a Meta export ZIP. ZIP imports extract only messages/inbox thread JSON files in memory; each thread is validated separately. Text only; no account connection, live sync or media import.", style = MaterialTheme.typography.bodySmall)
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
                supportingText = { Text("Used only to mark your own messages as outgoing. If blank, PhoenixOS matches your saved identity only when the exported sender label is an exact normalized name match.") },
                singleLine = true
            )
            Button(
                onClick = { launcher.launch(arrayOf("application/json", "text/json", "application/zip", "application/x-zip-compressed", "application/x-zip", "application/octet-stream")) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (busy) "Importing…" else "Choose JSON files or Meta ZIP") }
            AnimatedVisibility(visible = busy, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f)
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            AnimatedVisibility(visible = !busy, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.64f)
                ) {
                    Text(status, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private suspend fun saveMetaMessageExport(
    context: Context,
    platform: String,
    filename: String,
    threadIdentity: String,
    raw: String,
    parsed: MetaExportParseResult,
    selfSender: String
): MetaMessageSaveResult {
    val sourcePlatform = if (platform == "Facebook Messenger") "Facebook Messenger" else "Instagram"
    val conversationKey = MetaConversationIdentityPolicy.createConversationKey(
        platform = sourcePlatform,
        sourceIdentity = threadIdentity,
        title = parsed.title,
        participants = parsed.participants
    )
    // Scope identical JSON content to its own selected thread; same-named conversations
    // in separate folders must not collide on the globally unique source-import hash.
    val contentHash = sha256(sourcePlatform + "|" + conversationKey + "|" + raw)
    return DatabaseAccess.scope.withAccess {
        val db = LocalDatabase.get(context)
        val archive = db.archiveDao()
        val messageDao = db.messageDao()
        var insertedCount = 0
        var importedThreads = 0
        db.withTransaction {
            val now = System.currentTimeMillis()
            val importId = UUID.randomUUID().toString()
            val previouslyConfirmedSelfLabels = archive.conversations()
                .filter { it.platform.equals(sourcePlatform, ignoreCase = true) }
                .flatMap { existing ->
                    archive.aliasesForConversation(existing.conversationKey)
                        .filter { it.isSelf }
                        .map { it.senderLabel }
                }
            val effectiveSelfLabels = MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = parsed.participants,
                previouslyConfirmedSelfLabels = previouslyConfirmedSelfLabels,
                selectedSelfSender = selfSender,
                savedIdentityName = archive.identity()?.preferredName.orEmpty()
            )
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
                    ParticipantAlias(conversationKey, sender, sender in effectiveSelfLabels, now)
                })
                val occurrenceTracker = MessageOccurrenceTracker()
                parsed.messages.forEach { message ->
                    val outgoing = message.sender in effectiveSelfLabels
                    val occurrenceIndex = occurrenceTracker.next(
                        conversationKey, message.timestampMillis, message.sender, message.body
                    )
                    val row = SocialMessage(
                        platform = sourcePlatform,
                        sender = message.sender,
                        body = message.body,
                        receivedAt = message.timestampMillis,
                        conversationKey = conversationKey,
                        isOutgoing = outgoing,
                        occurrenceIndex = occurrenceIndex
                    )
                    val insertedId = messageDao.insert(row)
                    val messageId = if (insertedId == -1L) {
                        messageDao.findId(conversationKey, message.timestampMillis, message.sender, message.body, occurrenceIndex)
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
            } else if (selfSender.isNotBlank()) {
                // Apply a newly explicit self correction to a previously imported identical export.
                archive.saveAliases(parsed.participants.map { sender ->
                    ParticipantAlias(conversationKey, sender, sender in effectiveSelfLabels, now)
                })
                effectiveSelfLabels.forEach { sender ->
                    messageDao.markSenderOutgoing(conversationKey, sender)
                }
            }
        }
        MetaMessageSaveResult(insertedCount, importedThreads, conversationKey)
    }
}

private fun sha256(value: String): String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
