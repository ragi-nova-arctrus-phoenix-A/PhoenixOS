package app.socialos

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.socialos.connectors.ConnectorRegistry
import app.socialos.connectors.ImplementationStatus
import app.socialos.connectors.whatsapp.WhatsAppExportParser
import app.socialos.data.SocialMessage
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { PhoenixOSHome() } }
    }
}

@Composable
private fun PhoenixOSHome() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ownName by remember { mutableStateOf("You") }
    var importStatus by remember { mutableStateOf("Choose a WhatsApp .txt export to import it privately.") }
    var importing by remember { mutableStateOf(false) }
    var importedCount by remember { mutableIntStateOf(0) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                importing = true
                importStatus = "Reading and parsing the export on this device…"
                val result = withContext(Dispatchers.IO) {
                    runCatching { importWhatsAppExport(context, uri, ownName) }
                }
                result.onSuccess { imported ->
                    importedCount = imported.count
                    importStatus = if (imported.count == 0) {
                        "No messages were recognised. Check that this is an unmodified WhatsApp .txt export."
                    } else {
                        "Imported ${imported.count} messages from “${imported.label}”. Stored locally in encrypted app storage."
                    }
                }.onFailure { error ->
                    importStatus = error.message ?: "Import failed. Please try another text export."
                }
                importing = false
            }
        }
    }

    Scaffold { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text("PhoenixOS", style = MaterialTheme.typography.headlineLarge)
                Text("Private, on-device conversation intelligence")
            }
            item {
                ElevatedCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Import conversation history", style = MaterialTheme.typography.titleMedium)
                        Text("Start with a WhatsApp chat export (.txt). Select the file from your phone; PhoenixOS parses it locally and saves messages in encrypted on-device storage.")
                        OutlinedTextField(
                            value = ownName,
                            onValueChange = { ownName = it },
                            label = { Text("Your name in the exported chat") },
                            supportingText = { Text("Used only to identify your outgoing messages.") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { importLauncher.launch(arrayOf("text/plain", "application/octet-stream")) },
                            enabled = !importing && ownName.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (importing) "Importing…" else "Choose WhatsApp export") }
                        if (importing) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(importStatus, style = MaterialTheme.typography.bodySmall)
                        if (importedCount > 0) Text("Ready for local conversation-context processing.", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            item {
                ElevatedCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Understand your conversations", style = MaterialTheme.typography.titleMedium)
                        Text("PhoenixOS is being rebuilt around local conversation history, context analysis and reply recommendations. It will not send messages automatically.")
                        Text("No cloud AI. No PhoenixOS message server. No notification capture.")
                    }
                }
            }
            item { Text("Platform connectors", style = MaterialTheme.typography.titleLarge) }
            items(ConnectorRegistry.connectors) { connector ->
                ElevatedCard {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(connector.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                when (connector.implementationStatus) {
                                    ImplementationStatus.AVAILABLE -> "Available"
                                    ImplementationStatus.PARTIAL -> "Partial"
                                    ImplementationStatus.PLANNED -> "Planned"
                                },
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Text(connector.capabilities.accessMode, style = MaterialTheme.typography.bodyMedium)
                        Text(connector.capabilities.limitations, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "History: ${if (connector.capabilities.readHistory) "planned/supported" else "not available"} · " +
                                "Live updates: ${if (connector.capabilities.receiveLiveUpdates) "planned/supported" else "not available"} · " +
                                "Send: ${if (connector.capabilities.sendMessages) "optional" else "not enabled"}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
            item {
                Text("Connector status describes the planned integration contract, not a claim that the platform connection is already implemented.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private data class ImportResult(val label: String, val count: Int)

private suspend fun importWhatsAppExport(context: Context, uri: Uri, ownName: String): ImportResult {
    val displayName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "WhatsApp chat"

    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        input.readBytes().also { require(it.size <= 15 * 1024 * 1024) { "This export is larger than the 15 MB import limit." } }
    } ?: error("PhoenixOS could not open the selected file.")

    val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
    val parsed = WhatsAppExportParser.parse(text)
    require(parsed.isNotEmpty()) { "No WhatsApp messages were recognised in this file." }

    val key = "whatsapp:$displayName"
    val messages = parsed.map { message ->
        SocialMessage(
            platform = "WhatsApp",
            sender = message.sender,
            body = message.body,
            receivedAt = message.timestampMillis,
            conversationKey = key,
            isOutgoing = message.sender.equals(ownName.trim(), ignoreCase = true)
        )
    }
    LocalDatabase.get(context).messageDao().insertAll(messages)
    return ImportResult(displayName.removeSuffix(".txt"), messages.size)
}
