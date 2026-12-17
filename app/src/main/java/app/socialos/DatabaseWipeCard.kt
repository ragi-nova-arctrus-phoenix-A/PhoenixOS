package app.socialos

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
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
import app.socialos.security.LocalDataWipe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun isFullWipeConfirmationValid(value: String): Boolean = value == "ERASE"

@Composable
internal fun DatabaseWipeCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    val deviceCredentialAvailable = keyguard.isDeviceSecure
    var showConfirmation by remember { mutableStateOf(false) }
    var confirmationText by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    val authenticationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            scope.launch {
                busy = true
                status = "Erasing the encrypted archive…"
                try {
                    LocalDataWipe.eraseAllConversationData(context)
                    status = "All local conversation, People, relationship and insight data has been erased. PhoenixOS will create a new empty encrypted archive when needed. Imported originals outside PhoenixOS and installed local models were not changed."
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    status = error.message ?: "PhoenixOS could not complete the secure data wipe."
                } finally {
                    busy = false
                }
            }
        } else {
            status = "Device authentication was cancelled. No data was erased."
        }
    }

    ElevatedCard {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Erase all PhoenixOS conversation data", style = MaterialTheme.typography.titleMedium)
            Text(
                "This permanently deletes the encrypted database, including conversations, People profiles, relationships, insights, import history and the database encryption key. PhoenixOS-owned temporary media files are also removed. Local AI/speech models and appearance settings are kept.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "A secure device PIN, pattern or password is required before the wipe can proceed. This does not use a PhoenixOS-specific password.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = {
                    confirmationText = ""
                    showConfirmation = true
                },
                enabled = deviceCredentialAvailable && !busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (busy) "Erasing…" else "Erase all local data") }
            if (!deviceCredentialAvailable) {
                Text(
                    "Set a screen-lock PIN, pattern or password in Android Settings before using this feature.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (status.isNotBlank()) {
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (showConfirmation) {
        AlertDialog(
            onDismissRequest = { if (!busy) showConfirmation = false },
            title = { Text("Permanently erase PhoenixOS data?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This cannot be undone. Backup and restore are not available. Your encrypted archive and its key will be deleted.")
                    OutlinedTextField(
                        value = confirmationText,
                        onValueChange = { confirmationText = it },
                        label = { Text("Type ERASE to continue") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && isFullWipeConfirmationValid(confirmationText),
                    onClick = {
                        showConfirmation = false
                        val intent = keyguard.createConfirmDeviceCredentialIntent(
                            "Confirm your identity",
                            "Authenticate before permanently erasing PhoenixOS conversation data."
                        )
                        if (intent == null) {
                            status = "Android could not start device authentication. No data was erased."
                        } else {
                            authenticationLauncher.launch(intent)
                        }
                    }
                ) { Text("Continue to device authentication") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmation = false }, enabled = !busy) { Text("Cancel") }
            }
        )
    }
}
