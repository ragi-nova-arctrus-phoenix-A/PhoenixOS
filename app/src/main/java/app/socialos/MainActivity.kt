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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.socialos.connectors.ConnectorRegistry
import app.socialos.connectors.ImplementationStatus
import app.socialos.connectors.whatsapp.ImportedChatMessage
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

private data class ImportPreview(
    val label: String,
    val messages: List<ImportedChatMessage>
) {
    val participants: List<Pair<String, Int>>
        get() = messages.groupingBy { it.sender }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key to it.value }
}

@Composable
private fun PhoenixOSHome() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var importStatus by remember { mutableStateOf("Choose a WhatsApp .txt export to inspect it privately.") }
    var importing by remember { mutableStateOf(false) }
    var importedCount by remember { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf<ImportPreview?>(null) }
    var selectedSelf by remember { mutableStateOf("") }
    var preferredName by remember { mutableStateOf("") }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                importing = true
                preview = null
                importStatus = "Reading and identifying participants on this device…"
                val result = withContext(Dispatchers.IO) {
                    runCatching { readWhatsAppExport(context, uri) }
                }
                result.onSuccess { parsed ->
                    preview = parsed
                    selectedSelf = ""
                    preferredName = context.getSharedPreferences("phoenixos_profile", Context.MODE_PRIVATE)
                        .getString("preferred_name", "") ?: ""
                    importStatus = "Found ${parsed.messages.size} messages and ${parsed.participants.size} participant names. Nothing has been saved yet."
                }.onFailure { error ->
                    importStatus = error.message ?: "Import preview failed. Please try another text export."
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
                        Text("Choose a WhatsApp chat export. PhoenixOS first identifies the participants; you choose which name is yours before anything is saved.")
                        Button(
                            onClick = { importLauncher.launch(arrayOf("text/plain", "application/octet-stream")) },
                            enabled = !importing,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (importing) "Inspecting export…" else "Choose WhatsApp export") }
                        if (importing) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(importStatus, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (preview != null) {
                val currentPreview = preview!!
                item {
                    ElevatedCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Who are you in this chat?", style = MaterialTheme.typography.titleMedium)
                            Text("PhoenixOS found these participants in “${currentPreview.label}”. Select your name:")
                            currentPreview.participants.forEach { (person, count) ->
                                Row(
                                    Modifier.fillMaxWidth()
                                        .selectable(selected = selectedSelf == person, onClick = { selectedSelf = person })
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = selectedSelf == person, onClick = { selectedSelf = person })
                                    Column(Modifier.weight(1f)) {
                                        Text(person, style = MaterialTheme.typography.bodyLarge)
                                        Text("$count messages", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            HorizontalDivider()
                            Text("How should PhoenixOS refer to you?", style = MaterialTheme.typography.titleSmall)
                            OutlinedTextField(
                                value = preferredName,
                                onValueChange = { preferredName = it },
                                label = { Text("Your preferred name") },
                                placeholder = { Text("What should PhoenixOS call you?") },
                                supportingText = { Text("This is the name PhoenixOS will use when speaking to you.") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    scope.launch {
                                        importing = true
                                        importStatus = "Saving messages to encrypted local storage…"
                                        val result = withContext(Dispatchers.IO) {
                                            runCatching {
                                                saveWhatsAppImport(context, currentPreview, selectedSelf, preferredName.trim())
                                            }
                                        }
                                        result.onSuccess { count ->
                                            importedCount = count
                                            importStatus = "Imported $count messages from “${currentPreview.label}”. Your identity preference is saved on this device."
                                            preview = null
                                        }.onFailure { error ->
                                            importStatus = error.message ?: "Could not save this conversation."
                                        }
                                        importing = false
                                    }
                                },
                                enabled = !importing && selectedSelf.isNotBlank() && preferredName.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (importing) "Saving…" else "Confirm and import messages") }
                            TextButton(onClick = { preview = null }) { Text("Cancel") }
                        }
                    }
                }
            }
            if (importedCount > 0) {
                item {
                    Text("$importedCount messages imported. Ready for local conversation-context processing.", style = MaterialTheme.typography.labelMedium)
                }
            }
            item {
                ElevatedCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Understand your conversations", style = MaterialTheme.typography.titleMedium)
                        Text("PhoenixOS is being built around local conversation history, context analysis and reply recommendations. It will not send messages automatically.")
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

private fun readWhatsAppExport(context: Context, uri: Uri): ImportPreview {
    val displayName = context.contentResolver.query(
        uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
    )?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "WhatsApp chat"

    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val limit = 15 * 1024 * 1024
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= limit) { "This export is larger than the 15 MB import limit." }
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    } ?: error("PhoenixOS could not open the selected file.")

    val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
    val parsed = WhatsAppExportParser.parse(text)
    require(parsed.isNotEmpty()) {
        "PhoenixOS couldn't recognise the timestamps or message format in this export. No messages were saved. If it happens again, share the exported .txt here so I can match its exact format."
    }
    return ImportPreview(displayName.removeSuffix(".txt"), parsed)
}

private suspend fun saveWhatsAppImport(
    context: Context,
    preview: ImportPreview,
    selectedSelf: String,
    preferredName: String
): Int {
    require(selectedSelf.isNotBlank()) { "Select which participant is you." }
    require(preferredName.isNotBlank()) { "Enter the name PhoenixOS should use for you." }

    val key = "whatsapp:${preview.label}"
    val messages = preview.messages.map { message ->
        SocialMessage(
            platform = "WhatsApp",
            sender = message.sender,
            body = message.body,
            receivedAt = message.timestampMillis,
            conversationKey = key,
            isOutgoing = message.sender == selectedSelf
        )
    }
    LocalDatabase.get(context).messageDao().insertAll(messages)
    context.getSharedPreferences("phoenixos_profile", Context.MODE_PRIVATE)
        .edit()
        .putString("preferred_name", preferredName)
        .apply()
    return messages.size
}
