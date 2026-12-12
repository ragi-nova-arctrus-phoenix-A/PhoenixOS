package app.socialos

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.socialos.data.ContactIdentity
import app.socialos.data.RelationshipLink
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RelationshipMapCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var people by remember { mutableStateOf<List<ContactIdentity>>(emptyList()) }
    var links by remember { mutableStateOf<List<RelationshipLink>>(emptyList()) }
    var showAdd by remember { mutableStateOf(false) }
    var firstId by remember { mutableStateOf("") }
    var secondId by remember { mutableStateOf("") }
    var relation by remember { mutableStateOf("Friend") }
    var note by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Connections are only added when you confirm them.") }

    suspend fun refresh() {
        val data = withContext(Dispatchers.IO) {
            val dao = LocalDatabase.get(context).archiveDao()
            dao.contacts() to dao.relationshipLinks()
        }
        people = data.first
        links = data.second
    }
    LaunchedEffect(Unit) {
        runCatching { refresh() }.onFailure { status = it.message ?: "Could not load relationship map." }
    }

    ElevatedCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Relationship map", style = MaterialTheme.typography.titleMedium)
                    Text("Confirmed connections between people", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { showAdd = true }, enabled = people.size >= 2) { Text("Add link") }
            }
            if (people.isEmpty()) {
                Text("Add people in People & cross-chat identity first. Your own identity is excluded from this list.")
            } else {
                Text("People · ${people.size}", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    people.forEach { person ->
                        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant) {
                            Text(person.displayName, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                HorizontalDivider()
                Text("Connections · ${links.size}", style = MaterialTheme.typography.labelLarge)
                if (links.isEmpty()) {
                    Text("No connections confirmed yet. Add a link between two people to start building the map. PhoenixOS will not assume two people are close just because they appear in the same group chat.", style = MaterialTheme.typography.bodySmall)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(links, key = { "${it.personAId}:${it.personBId}" }) { link ->
                            val a = people.firstOrNull { it.contactId == link.personAId }?.displayName ?: "Unknown person"
                            val b = people.firstOrNull { it.contactId == link.personBId }?.displayName ?: "Unknown person"
                            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("$a  ↔  $b", style = MaterialTheme.typography.bodyLarge)
                                        Text(link.relationshipLabel + if (link.note.isNotBlank()) " · ${link.note}" else "", style = MaterialTheme.typography.bodySmall)
                                        Text("Manually confirmed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    TextButton(onClick = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                LocalDatabase.get(context).archiveDao().deleteRelationshipLink(link.personAId, link.personBId)
                                            }
                                            status = "Connection removed."
                                            refresh()
                                        }
                                    }) { Text("Remove") }
                                }
                            }
                        }
                    }
                }
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Confirm a connection") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose two people and describe their connection. This is stored as user-confirmed, not AI-inferred.")
                    Text("First person", style = MaterialTheme.typography.labelMedium)
                    people.forEach { person ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = firstId == person.contactId, onClick = { firstId = person.contactId })
                            Text(person.displayName)
                        }
                    }
                    HorizontalDivider()
                    Text("Second person", style = MaterialTheme.typography.labelMedium)
                    people.filter { it.contactId != firstId }.forEach { person ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = secondId == person.contactId, onClick = { secondId = person.contactId })
                            Text(person.displayName)
                        }
                    }
                    OutlinedTextField(value = relation, onValueChange = { relation = it }, label = { Text("Connection") }, singleLine = true)
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Optional note") }, minLines = 2)
                }
            },
            confirmButton = {
                TextButton(enabled = firstId.isNotBlank() && secondId.isNotBlank() && firstId != secondId && relation.isNotBlank(), onClick = {
                    scope.launch {
                        val ordered = listOf(firstId, secondId).sorted()
                        withContext(Dispatchers.IO) {
                            LocalDatabase.get(context).archiveDao().saveRelationshipLink(
                                RelationshipLink(ordered[0], ordered[1], relation.trim(), note.trim(), System.currentTimeMillis())
                            )
                        }
                        showAdd = false
                        firstId = ""
                        secondId = ""
                        relation = "Friend"
                        note = ""
                        status = "Connection saved as manually confirmed."
                        refresh()
                    }
                }) { Text("Confirm link") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}
