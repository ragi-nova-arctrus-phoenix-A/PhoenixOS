package app.socialos

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import app.socialos.data.ContactIdentity
import app.socialos.data.ParticipantCandidate
import app.socialos.data.ParticipantContactLink
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
internal fun ContactsManagerCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var contacts by remember { mutableStateOf<List<ContactIdentity>>(emptyList()) }
    var candidates by remember { mutableStateOf<List<ParticipantCandidate>>(emptyList()) }
    var newName by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf<ParticipantCandidate?>(null) }
    var editing by remember { mutableStateOf<ContactIdentity?>(null) }
    var editName by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<ContactIdentity?>(null) }
    var avatarEditing by remember { mutableStateOf<ContactIdentity?>(null) }
    var status by remember { mutableStateOf("People are linked only when you confirm the match.") }

    suspend fun refresh() {
        val result = withContext(Dispatchers.IO) {
            val dao = LocalDatabase.get(context).archiveDao()
            dao.contacts() to dao.participantCandidates()
        }
        contacts = result.first
        candidates = result.second
    }

    LaunchedEffect(Unit) { runCatching { refresh() }.onFailure { status = it.message ?: "Could not load local contacts." } }

    ElevatedCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("People & cross-chat identity", style = MaterialTheme.typography.titleMedium)
            Text("Create a person once, then explicitly link sender labels from different imported chats to that person. PhoenixOS never merges identities automatically.")
            OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("New person") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    val label = newName.trim()
                    if (label.isNotEmpty()) scope.launch {
                        creating = true
                        runCatching {
                            withContext(Dispatchers.IO) {
                                val now = System.currentTimeMillis()
                                LocalDatabase.get(context).archiveDao().createContact(ContactIdentity(UUID.randomUUID().toString(), label, now, now))
                            }
                        }.onSuccess {
                            newName = ""
                            status = "Person added to your local identity list."
                            refresh()
                        }.onFailure { status = it.message ?: "Could not create person." }
                        creating = false
                    }
                },
                enabled = newName.isNotBlank() && !creating,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (creating) "Adding…" else "Add person") }

            if (contacts.isNotEmpty()) {
                Text("Saved people · ${contacts.size}", style = MaterialTheme.typography.titleSmall)
                contacts.forEach { person ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AvatarBadge(person.avatarKey)
                            Column {
                                Text(person.displayName, style = MaterialTheme.typography.bodyLarge)
                                Text("${candidates.count { it.linkedContactId == person.contactId }} linked sender labels", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        TextButton(onClick = { avatarEditing = person }) { Text("Avatar") }
                        TextButton(onClick = { editing = person; editName = person.displayName }) { Text("Rename") }
                        TextButton(onClick = { deleting = person }) { Text("Delete") }
                    }
                }
            } else Text("No people added yet. Create a person above, then link chat participants below.", style = MaterialTheme.typography.bodySmall)

            HorizontalDivider()
            Text("Sender labels from imported chats", style = MaterialTheme.typography.titleSmall)
            if (candidates.isEmpty()) Text("Import a conversation to see its participant labels here.", style = MaterialTheme.typography.bodySmall)
            else candidates.forEach { candidate ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(candidate.senderLabel, style = MaterialTheme.typography.bodyLarge)
                    Text("${candidate.conversationLabel} · ${candidate.messageCount} messages", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(candidate.linkedContactName?.let { "Linked to $it" } ?: "Not linked", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { linking = candidate }) { Text(if (candidate.linkedContactId == null) "Link" else "Change") }
                        if (candidate.linkedContactId != null) TextButton(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { LocalDatabase.get(context).archiveDao().unlinkParticipant(candidate.conversationKey, candidate.senderLabel) }
                                refresh()
                            }
                        }) { Text("Unlink") }
                    }
                    HorizontalDivider()
                }
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    linking?.let { candidate ->
        AlertDialog(
            onDismissRequest = { linking = null },
            title = { Text("Link sender label") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${candidate.senderLabel} · ${candidate.conversationLabel}")
                    if (contacts.isEmpty()) Text("Create a person first, then return here to link this label.")
                    contacts.forEach { person ->
                        TextButton(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    LocalDatabase.get(context).archiveDao().confirmParticipantContactLink(ParticipantContactLink(candidate.conversationKey, candidate.senderLabel, person.contactId, System.currentTimeMillis()))
                                }
                                linking = null
                                status = "Link confirmed. This label now belongs to ${person.displayName}."
                                refresh()
                            }
                        }) { Text(person.displayName) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { linking = null }) { Text("Close") } }
        )
    }

    editing?.let { person ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Rename person") },
            text = { OutlinedTextField(value = editName, onValueChange = { editName = it }, singleLine = true, label = { Text("Display name") }) },
            confirmButton = { TextButton(enabled = editName.isNotBlank(), onClick = {
                scope.launch {
                    withContext(Dispatchers.IO) { LocalDatabase.get(context).archiveDao().renameContact(person.contactId, editName.trim(), System.currentTimeMillis()) }
                    editing = null
                    refresh()
                }
            }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }


    avatarEditing?.let { person ->
        val choices = listOf("phoenix" to "🪽", "sun" to "☀️", "moon" to "🌙", "star" to "⭐", "leaf" to "🌿", "wave" to "🌊", "fox" to "🦊", "cat" to "🐈", "owl" to "🦉", "bear" to "🐻", "flower" to "🌸", "comet" to "☄️")
        AlertDialog(
            onDismissRequest = { avatarEditing = null },
            title = { Text("Choose an avatar") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Built-in placeholders work offline. Photo upload can be added later.")
                    choices.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            row.forEach { (key, glyph) ->
                                TextButton(onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            LocalDatabase.get(context).archiveDao().updateContactAvatar(person.contactId, key, System.currentTimeMillis())
                                        }
                                        avatarEditing = null
                                        refresh()
                                    }
                                }) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(glyph, style = MaterialTheme.typography.headlineMedium)
                                        if (person.avatarKey == key) Text("Selected", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { avatarEditing = null }) { Text("Close") } }
        )
    }

    deleting?.let { person ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${person.displayName}?") },
            text = { Text("This removes this person and all confirmed sender-label links. Imported conversations and messages remain untouched.") },
            confirmButton = { TextButton(onClick = {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        val dao = LocalDatabase.get(context).archiveDao()
                        dao.deleteLinksForContact(person.contactId)
                        dao.deleteContact(person.contactId)
                    }
                    deleting = null
                    refresh()
                }
            }) { Text("Delete person") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AvatarBadge(key: String) {
    val glyph = when (key) {
        "sun" -> "☀️"; "moon" -> "🌙"; "star" -> "⭐"; "leaf" -> "🌿"
        "wave" -> "🌊"; "fox" -> "🦊"; "cat" -> "🐈"; "owl" -> "🦉"
        "bear" -> "🐻"; "flower" -> "🌸"; "comet" -> "☄️"; else -> "🪽"
    }
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
        Text(glyph, modifier = Modifier.padding(8.dp), style = MaterialTheme.typography.headlineSmall)
    }
}
