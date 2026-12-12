package app.socialos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.socialos.connectors.ConnectorRegistry
import app.socialos.connectors.ImplementationStatus

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { PhoenixOSHome() } }
    }
}

@Composable
private fun PhoenixOSHome() {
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
                        Text("Understand your conversations", style = MaterialTheme.typography.titleMedium)
                        Text("PhoenixOS is being rebuilt around local conversation history, context analysis and reply recommendations. It will not send messages automatically.")
                        Text("No cloud AI. No PhoenixOS message server. No notification capture in this build.")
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
                Text(
                    "Connector status describes the planned integration contract, not a claim that the platform connection is already implemented.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
