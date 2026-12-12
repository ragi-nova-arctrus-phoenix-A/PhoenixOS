package app.socialos

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.socialos.data.MessageRepository
import app.socialos.data.SocialMessage
import app.socialos.security.LocalDatabase

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = MessageRepository(LocalDatabase.get(this).messageDao())
        setContent {
            MaterialTheme {
                PhoenixOSHome(
                    onEnableCapture = { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                    loadMessages = { repository.latest() }
                )
            }
        }
    }
}

@Composable
private fun PhoenixOSHome(onEnableCapture: () -> Unit,
                          loadMessages: suspend () -> List<SocialMessage>) {
    var messages by remember { mutableStateOf(emptyList<SocialMessage>()) }
    LaunchedEffect(Unit) { messages = loadMessages() }
    Scaffold { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("PhoenixOS", style = MaterialTheme.typography.headlineLarge)
                Text("Your private social command centre")
            }
            item {
                ElevatedCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Message capture", style = MaterialTheme.typography.titleMedium)
                        Text("Grant notification access to collect supported incoming message notifications.")
                        Button(onClick = onEnableCapture) { Text("Configure notification access") }
                    }
                }
            }
            item { Text("Recent messages", style = MaterialTheme.typography.titleLarge) }
            if (messages.isEmpty()) item {
                Text("Nothing captured yet. New supported notifications will appear here.")
            } else items(messages) { message ->
                ElevatedCard {
                    Column(Modifier.padding(14.dp)) {
                        Text(message.sender, style = MaterialTheme.typography.titleMedium)
                        Text(message.platform)
                        Text(message.body)
                    }
                }
            }
            item {
                Text("AI replies and automatic sending are not implemented in this foundation build. " +
                    "They will be added only through local inference and platform-supported send actions.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
