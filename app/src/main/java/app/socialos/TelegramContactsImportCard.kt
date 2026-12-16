package app.socialos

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
import app.socialos.connectors.telegram.TelegramContactsParser
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest

@Composable
internal fun TelegramContactsImportCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Optional non-AI import: choose a Telegram Desktop contacts-only JSON export. Chat/message exports are rejected.") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            busy = true
            status = "Validating contacts-only export…"
            try {
                val (filename, parsed) = withContext(Dispatchers.IO) {
                    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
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
                            require(total <= TelegramContactsParser.MAX_INPUT_CHARACTERS) {
                                "This Telegram contacts export exceeds the 5 MB import limit."
                            }
                            output.write(buffer, 0, count)
                        }
                        output.toString(Charsets.UTF_8.name())
                    } ?: error("PhoenixOS could not open the selected JSON export.")
                    name to TelegramContactsParser.parse(json)
                }
                val imported = DatabaseAccess.scope.withAccess {
                    val db = LocalDatabase.get(context)
                    db.withTransaction {
                        val now = System.currentTimeMillis()
                        parsed.forEach { contact ->
                            val key = TelegramContactsParser.identityKey(contact)
                            val id = "telegram-contact:" + sha256(key)
                            db.archiveDao().saveImportedContact(
                                contactId = id,
                                displayName = contact.displayName,
                                createdAt = now,
                                updatedAt = now,
                                avatarKey = "phoenix",
                                phoneNumbers = contact.phoneNumber,
                                emailAddresses = "",
                                organization = "",
                                notes = "Source: Telegram Desktop contacts-only export"
                            )
                        }
                    }
                    parsed.size
                }
                status = "Imported or updated $imported contact(s) from $filename. Only names and phone numbers were saved. Telegram messages, frequent-contact rankings and chat metadata were not imported or analysed."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                status = error.message ?: "Could not import this Telegram contacts export."
            } finally {
                busy = false
            }
        }
    }
    ElevatedCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Telegram contacts (non-AI)", style = MaterialTheme.typography.titleMedium)
            Text(
                "In Telegram Desktop, export only Contacts and choose machine-readable JSON. Select the contacts-only result.json here. Do not select a full export containing chats. PhoenixOS rejects exports with chat collections and stores only contact names and phone numbers; no Telegram account connection, message import, AI analysis, indexing or reply generation is provided.",
                style = MaterialTheme.typography.bodySmall
            )
            Button(
                onClick = { launcher.launch(arrayOf("application/json", "text/json", "application/octet-stream")) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (busy) "Importing…" else "Choose contacts-only JSON") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun sha256(value: String): String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
