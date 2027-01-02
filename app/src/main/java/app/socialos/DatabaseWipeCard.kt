package app.socialos

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
internal fun DatabaseWipeCard(onWiped: () -> Unit = {}) {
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
                status = "Erasing your PhoenixOS conversation data…"
                try {
                    LocalDataWipe.eraseAllConversationData(context)
                    status = "Your PhoenixOS conversation data has been erased. Your AI files and appearance settings were kept."
                    onWiped()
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

    AuroraGlassSurface(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Erase PhoenixOS conversation data", style = MaterialTheme.typography.titleMedium)
            Text(
                "This permanently removes imported chats, People profiles, relationships, saved insights, import history and PhoenixOS-owned temporary media. Your original export files, installed AI/speech models and appearance preferences are kept.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "To prevent accidental deletion, you must type ERASE and confirm using your Android screen-lock PIN, pattern or password. No separate PhoenixOS password is needed.",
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
            ) { Text(if (busy) "Erasing…" else "Erase all conversation data") }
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
                        @Suppress("DEPRECATION")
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
