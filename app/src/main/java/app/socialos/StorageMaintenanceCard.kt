package app.socialos

import androidx.compose.animation.animateContentSize

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import android.app.Activity
import android.content.ContextWrapper
import app.socialos.intelligence.LocalModelRuntimeAdapter
import app.socialos.security.LocalDataWiper
import app.socialos.security.WipePassword
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.socialos.media.TemporaryMediaCacheCleanup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** User-visible, narrowly scoped maintenance for PhoenixOS-owned temporary processing files. */
@Composable
fun StorageMaintenanceCard(localModelRuntime: LocalModelRuntimeAdapter) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshToken by remember { mutableIntStateOf(0) }
    var cacheBytes by remember { mutableStateOf(0L) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var wipePassword by remember { mutableStateOf("") }
    var wipePasswordConfirm by remember { mutableStateOf("") }
    var wipeConfirmWord by remember { mutableStateOf("") }
    var wipeDialogOpen by remember { mutableStateOf(false) }
    var wipeBusy by remember { mutableStateOf(false) }
    var wipeConfigured by remember { mutableStateOf(WipePassword.isConfigured(context)) }

    LaunchedEffect(refreshToken) {
        cacheBytes = withContext(Dispatchers.IO) {
            TemporaryMediaCacheCleanup.ownedTemporaryBytes(context.cacheDir)
        }
    }

    AuroraGlassSurface(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Local storage", style = MaterialTheme.typography.titleMedium)
            Text(
                "PhoenixOS periodically removes its own temporary processing files after 24 hours. You can also clean stale temporary files here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("PhoenixOS temporary cache")
                Text(formatStorageBytes(cacheBytes), style = MaterialTheme.typography.labelLarge)
            }
            Text(
                "This action never deletes imported conversations, original files, local AI models, speech models or the encrypted database.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = {
                    if (busy) return@Button
                    scope.launch {
                        busy = true
                        try {
                            val removed = withContext(Dispatchers.IO) {
                                TemporaryMediaCacheCleanup.deleteStaleTemporaryFiles(context.cacheDir)
                            }
                            refreshToken++
                            status = if (removed == 0) {
                                "No stale temporary files needed cleaning."
                            } else {
                                "Cleaned $removed stale temporary file(s)."
                            }
                        } catch (error: Exception) {
                            if (error is CancellationException) throw error
                            status = error.message ?: "Could not clean temporary files."
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (busy) "Cleaning…" else "Clean stale temporary files")
            }
            if (status.isNotBlank()) {
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            Text("Erase local PhoenixOS data", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
            Text(
                "This permanently removes your encrypted chat archive, People memories, relationship links, assistant sessions and imported local AI models. It does not delete original exports stored elsewhere on your phone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!wipeConfigured) {
                Text("Set a separate password before the destructive erase control can be used. Use at least 8 characters.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = wipePassword,
                    onValueChange = { wipePassword = it.take(128) },
                    label = { Text("New wipe password") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = wipePasswordConfirm,
                    onValueChange = { wipePasswordConfirm = it.take(128) },
                    label = { Text("Confirm wipe password") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (wipePassword.length < 8) {
                            status = "Use a password with at least 8 characters."
                        } else if (wipePassword != wipePasswordConfirm) {
                            status = "The passwords do not match."
                        } else {
                            val password = wipePassword.toCharArray()
                            wipePassword = ""
                            wipePasswordConfirm = ""
                            scope.launch {
                                wipeBusy = true
                                try {
                                    withContext(Dispatchers.Default) { WipePassword.configure(context, password) }
                                    wipeConfigured = true
                                    status = "Wipe password saved. It will be required before erasing local data."
                                } catch (error: Exception) {
                                    status = error.message ?: "Could not save the wipe password."
                                } finally {
                                    wipeBusy = false
                                }
                            }
                        }
                    },
                    enabled = !wipeBusy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Set wipe password") }
            } else {
                OutlinedTextField(
                    value = wipePassword,
                    onValueChange = { wipePassword = it.take(128) },
                    label = { Text("Wipe password") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val password = wipePassword.toCharArray()
                        wipePassword = ""
                        scope.launch {
                            wipeBusy = true
                            try {
                                val accepted = withContext(Dispatchers.Default) { WipePassword.verify(context, password) }
                                if (accepted) {
                                    wipeConfirmWord = ""
                                    wipeDialogOpen = true
                                } else {
                                    status = "That password was not correct. No data was changed."
                                }
                            } catch (error: Exception) {
                                status = error.message ?: "Could not verify the wipe password."
                            } finally {
                                wipeBusy = false
                            }
                        }
                    },
                    enabled = !wipeBusy && wipePassword.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Continue to erase local data") }
            }
        }
    }
    if (wipeDialogOpen) {
        AlertDialog(
            onDismissRequest = { if (!wipeBusy) wipeDialogOpen = false },
            title = { Text("Permanently erase PhoenixOS data?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("This cannot be undone. PhoenixOS will close after deleting its encrypted archive, People and relationship data, assistant history, imported language models and app-owned processing data.")
                    Text("Original exported files outside PhoenixOS will remain untouched.")
                    OutlinedTextField(
                        value = wipeConfirmWord,
                        onValueChange = { wipeConfirmWord = it.take(12) },
                        label = { Text("Type ERASE to confirm") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (wipeBusy || wipeConfirmWord != "ERASE") return@TextButton
                        scope.launch {
                            wipeBusy = true
                            status = "Erasing encrypted local data…"
                            try {
                                withContext(NonCancellable) { LocalDataWiper.wipe(context, localModelRuntime) }
                                wipeConfigured = false
                                wipeDialogOpen = false
                                context.findActivity()?.finish()
                            } catch (error: Exception) {
                                status = error.message ?: "The local-data wipe could not be completed."
                            } finally {
                                wipeBusy = false
                            }
                        }
                    },
                    enabled = !wipeBusy && wipeConfirmWord == "ERASE"
                ) { Text(if (wipeBusy) "Erasing…" else "Erase everything") }
            },
            dismissButton = {
                TextButton(onClick = { if (!wipeBusy) wipeDialogOpen = false }, enabled = !wipeBusy) {
                    Text("Cancel")
                }
            }
        )
    }
}

private tailrec fun android.content.Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun formatStorageBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "%.1f KB".format(bytes / 1024.0)
    else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
}
