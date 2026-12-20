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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import app.socialos.connectors.androidsms.AndroidSmsBackupParseResult
import app.socialos.connectors.androidsms.AndroidSmsBackupParser
import app.socialos.intelligence.ConversationMemoryWorkQueue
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

private data class AndroidSmsBackupSaveResult(
    val insertedMessages: Int,
    val importedThreads: Int,
    val conversationKeys: Set<String>
)

@Composable
internal fun AndroidSmsBackupImportCard(onConversationsImported: (Set<String>) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Import a user-selected SMS Backup & Restore XML snapshot. MMS and RCS are not included.") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            busy = true
            status = "Reading and validating the SMS export locally…"
            try {
                val parsedData = withContext(Dispatchers.IO) {
                    val name = displayName(context, uri)
                    val xml = context.contentResolver.openInputStream(uri)?.use { input ->
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8 * 1024)
                        var total = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= AndroidSmsBackupParser.MAX_XML_CHARACTERS) {
                                "This XML export exceeds the 20 MB import limit."
                            }
                            output.write(buffer, 0, count)
                        }
                        output.toString(Charsets.UTF_8.name())
                    } ?: error("PhoenixOS could not open the selected XML file.")
                    name to AndroidSmsBackupParser.parse(xml)
                }
                val saved = saveAndroidSmsBackup(context, parsedData.first, parsedData.second)
                if (saved.conversationKeys.isNotEmpty()) {
                    onConversationsImported(saved.conversationKeys)
                    scope.launch(Dispatchers.IO) {
                        saved.conversationKeys.forEach { conversationKey ->
                            runCatchingCancellable {
                                ConversationMemoryWorkQueue.enqueueAndDrain(context.applicationContext, listOf(conversationKey))
                            }
                        }
                    }
                }
                status = "Imported ${saved.insertedMessages} new SMS message(s) across ${saved.importedThreads} contact thread(s). ${parsedData.second.ignoredRecordCount} unsupported or incomplete record(s) were skipped. Messages remain local."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                status = error.message ?: "Could not import this SMS backup. No unsupported records were added."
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
            Text("Import Android SMS backup", style = MaterialTheme.typography.titleMedium)
            Text(
                "Choose an XML backup created by SMS Backup & Restore or another exporter using the same format. This is a one-time snapshot import; PhoenixOS will not become your default SMS app.",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "SMS only: MMS attachments, RCS, live updates and sending are not imported or enabled.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = { launcher.launch(arrayOf("application/xml", "text/xml", "application/octet-stream")) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (busy) "Importing…" else "Choose SMS backup XML") }
            AnimatedVisibility(
                visible = busy,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(
                        status,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            AnimatedVisibility(
                visible = !busy,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.64f)
                ) {
                    Text(
                        status,
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private suspend fun saveAndroidSmsBackup(
    context: Context,
    sourceName: String,
    parsed: AndroidSmsBackupParseResult
): AndroidSmsBackupSaveResult {
    val grouped = parsed.messages.groupBy { AndroidSmsBackupParser.normalizedAddress(it.address) }
    return DatabaseAccess.scope.withAccess {
        val db = LocalDatabase.get(context)
        val archive = db.archiveDao()
        val messageDao = db.messageDao()
        var insertedTotal = 0
        var importedThreads = 0
        val conversationKeys = linkedSetOf<String>()
        db.withTransaction {
            grouped.forEach { (normalisedAddress, messages) ->
                val address = messages.first().address
                val conversationKey = "android-sms:${sha256(normalisedAddress)}"
                conversationKeys += conversationKey
                val contentHash = sha256(conversationKey + messages.joinToString("") {
                    "${it.timestampMillis}:${it.isOutgoing}:${it.body.length}:${it.body}"
                })
                val importId = UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                val insertedImport = archive.insertImport(
                    SourceImport(
                        importId = importId,
                        platform = "Android SMS export",
                        conversationKey = conversationKey,
                        sourceLabel = sourceName,
                        contentHash = contentHash,
                        importedAt = now,
                        messageCount = messages.size
                    )
                )
                if (insertedImport == -1L) return@forEach
                archive.upsertConversation(
                    conversationKey = conversationKey,
                    platform = "Android SMS export",
                    displayLabel = address,
                    firstImportedAt = messages.minOf { it.timestampMillis },
                    lastImportedAt = messages.maxOf { it.timestampMillis }
                )
                archive.saveAliases(
                    listOf(
                        ParticipantAlias(conversationKey, address, false, now),
                        ParticipantAlias(conversationKey, "You", true, now)
                    )
                )
                val occurrenceTracker = MessageOccurrenceTracker()
                messages.forEach { message ->
                    val sender = if (message.isOutgoing) "You" else address
                    val occurrenceIndex = occurrenceTracker.next(
                        conversationKey, message.timestampMillis, sender, message.body
                    )
                    val row = SocialMessage(
                        platform = "Android SMS export",
                        sender = sender,
                        body = message.body,
                        receivedAt = message.timestampMillis,
                        conversationKey = conversationKey,
                        isOutgoing = message.isOutgoing,
                        occurrenceIndex = occurrenceIndex
                    )
                    val insertedId = messageDao.insert(row)
                    val messageId = if (insertedId == -1L) {
                        messageDao.findId(conversationKey, message.timestampMillis, sender, message.body, occurrenceIndex)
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
                importedThreads++
            }
        }
        AndroidSmsBackupSaveResult(insertedTotal, importedThreads, conversationKeys)
    }
}

private fun displayName(context: Context, uri: Uri): String =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    } ?: "SMS backup.xml"

private fun sha256(value: String): String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
