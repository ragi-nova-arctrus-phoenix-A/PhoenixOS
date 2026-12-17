package app.socialos

import androidx.compose.animation.animateContentSize

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** User-visible, narrowly scoped maintenance for PhoenixOS-owned temporary processing files. */
@Composable
fun StorageMaintenanceCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshToken by remember { mutableIntStateOf(0) }
    var cacheBytes by remember { mutableStateOf(0L) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    LaunchedEffect(refreshToken) {
        cacheBytes = withContext(Dispatchers.IO) {
            TemporaryMediaCacheCleanup.ownedTemporaryBytes(context.cacheDir)
        }
    }

    Card(Modifier.fillMaxWidth().animateContentSize()) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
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
        }
    }
}

private fun formatStorageBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "%.1f KB".format(bytes / 1024.0)
    else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
}
