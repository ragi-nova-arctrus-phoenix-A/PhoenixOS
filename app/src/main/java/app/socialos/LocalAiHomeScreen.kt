package app.socialos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.socialos.security.LocalDatabase
import app.socialos.data.ArchivedConversation
import app.socialos.data.ContactIdentity
import app.socialos.intelligence.LocalContextBundle
import app.socialos.intelligence.LocalContextEngine
import app.socialos.intelligence.OfflineReplyDraftEngine
import app.socialos.intelligence.ReplyDraft
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun LocalAiHomeScreen(onImportHistory: () -> Unit, onNavigate: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var conversations by remember { mutableStateOf<List<ArchivedConversation>>(emptyList()) }
    var contacts by remember { mutableStateOf<List<ContactIdentity>>(emptyList()) }
    var selectedContact by remember { mutableStateOf<ContactIdentity?>(null) }
    var contactMenuOpen by remember { mutableStateOf(false) }
    var selectedConversation by remember { mutableStateOf<ArchivedConversation?>(null) }
    var conversationMenuOpen by remember { mutableStateOf(false) }
    var focus by remember { mutableStateOf("") }
    var contextBundle by remember { mutableStateOf<LocalContextBundle?>(null) }
    var contextStatus by remember { mutableStateOf("Choose an archived conversation to prepare local context.") }
    var preparing by remember { mutableStateOf(false) }
    var replyDrafts by remember { mutableStateOf<List<ReplyDraft>>(emptyList()) }
    var replyStatus by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val db = LocalDatabase.get(context)
        val loaded = withContext(Dispatchers.IO) {
            db.archiveDao().conversations() to db.archiveDao().contacts()
        }
        conversations = loaded.first
        contacts = loaded.second
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            "P",
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("PHOENIXOS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Text("Your conversations, understood.", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text(
                    "A private space to make sense of the people and conversations that matter.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Surface(Modifier.size(8.dp), shape = RoundedCornerShape(50), color = Color(0xFFE3A13B)) {}
                        Column(Modifier.weight(1f)) {
                            Text("Local AI engine not connected", style = MaterialTheme.typography.labelLarge)
                            Text("Conversation understanding and reply generation are not active yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Button(onClick = onImportHistory, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Text("Bring in conversation history")
                }
                Text(
                    "Nothing is uploaded. Your archive stays on this device.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("LOCAL CONTEXT", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text("Prepare a focused slice of an imported conversation. This runs on your device and does not generate or send replies.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box {
                    OutlinedButton(onClick = { conversationMenuOpen = true }, modifier = Modifier.fillMaxWidth(), enabled = conversations.isNotEmpty()) {
                        Text(selectedConversation?.displayLabel ?: if (conversations.isEmpty()) "No imported conversations yet" else "Choose a conversation")
                    }
                    DropdownMenu(expanded = conversationMenuOpen, onDismissRequest = { conversationMenuOpen = false }) {
                        conversations.forEach { conversation ->
                            DropdownMenuItem(
                                text = { Text(conversation.displayLabel) },
                                onClick = {
                                    selectedConversation = conversation
                                    selectedContact = null
                                    contextBundle = null
                                    replyDrafts = emptyList()
                                    replyStatus = ""
                                    conversationMenuOpen = false
                                }
                            )
                        }
                    }
                }
                Text("OR BUILD A PERSON THREAD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Box {
                    OutlinedButton(onClick = { contactMenuOpen = true }, modifier = Modifier.fillMaxWidth(), enabled = contacts.isNotEmpty()) {
                        Text(selectedContact?.displayName ?: if (contacts.isEmpty()) "No manually linked people yet" else "Choose a person across chats")
                    }
                    DropdownMenu(expanded = contactMenuOpen, onDismissRequest = { contactMenuOpen = false }) {
                        contacts.forEach { person ->
                            DropdownMenuItem(
                                text = { Text(person.displayName) },
                                onClick = {
                                    selectedContact = person
                                    selectedConversation = null
                                    contextBundle = null
                                    replyDrafts = emptyList()
                                    replyStatus = ""
                                    contactMenuOpen = false
                                }
                            )
                        }
                    }
                }
                Text(
                    "Person threads use only sender labels you have manually linked. Other group participants are excluded; your own outgoing messages are retained.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = focus,
                    onValueChange = { focus = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("What are you focusing on?") },
                    placeholder = { Text("e.g. weekend plans, an earlier question…") },
                    singleLine = true
                )
                Button(
                    onClick = {
                        val person = selectedContact ?: return@Button
                        scope.launch {
                            preparing = true
                            contextStatus = "Preparing this person's linked history across chats…"
                            val bundle = withContext(Dispatchers.IO) {
                                val messages = LocalDatabase.get(context).messageDao().contextMessagesForContact(person.contactId, 160)
                                LocalContextEngine.build(messages, focus, maxMessages = 32, maxCharacters = 8_000)
                            }
                            contextBundle = bundle
                            contextStatus = if (bundle.messages.isEmpty()) {
                                "No messages found for this person. Check that their sender labels are linked in People."
                            } else {
                                "Prepared ${bundle.messages.size} messages across ${bundle.messages.map { it.conversationKey }.distinct().size} linked conversations."
                            }
                            preparing = false
                        }
                    },
                    enabled = selectedContact != null && !preparing,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (preparing) "Preparing…" else "Prepare cross-chat person context") }
                Button(
                    onClick = {
                        val chosen = selectedConversation ?: return@Button
                        scope.launch {
                            preparing = true
                            contextStatus = "Preparing context locally…"
                            val bundle = withContext(Dispatchers.IO) {
                                val messages = LocalDatabase.get(context).messageDao().contextMessages(chosen.conversationKey, 120)
                                LocalContextEngine.build(messages, focus)
                            }
                            contextBundle = bundle
                            contextStatus = if (bundle.messages.isEmpty()) "No usable messages found in this conversation." else "Prepared ${bundle.messages.size} messages from ${bundle.totalAvailable} available messages."
                            preparing = false
                        }
                    },
                    enabled = selectedConversation != null && !preparing,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (preparing) "Preparing…" else "Prepare local context") }
                Text(contextStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                contextBundle?.let { bundle ->
                    if (bundle.topicHints.isNotEmpty()) {
                        Text("Recurring terms in this slice: ${bundle.topicHints.joinToString(", ")}", style = MaterialTheme.typography.labelMedium)
                    }
                    Text("${bundle.characterCount} characters · ${bundle.focusMatchedCount} topic matches · ${bundle.recentContinuityCount} recent turns retained · ${bundle.omittedCount} omitted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    bundle.messages.takeLast(8).forEach { message ->
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp)) {
                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(if (message.isOutgoing) "You" else message.sender, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(message.body, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    val latestIncoming = bundle.messages.lastOrNull { !it.isOutgoing }
                    Button(
                        onClick = {
                            replyDrafts = latestIncoming?.let { OfflineReplyDraftEngine.create(it.body) }.orEmpty()
                            replyStatus = if (replyDrafts.isEmpty()) "No incoming message is available in this context window." else "Starter drafts based on the latest incoming message."
                        },
                        enabled = latestIncoming != null,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Create reply starters") }
                    if (replyStatus.isNotBlank()) {
                        Text(replyStatus, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    replyDrafts.forEach { draft ->
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(draft.style.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                Text(draft.text, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    Text("Simple offline starter drafts, not AI-generated replies. Edit before using; nothing is sent.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Text("YOUR WORKSPACE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WorkspaceTile(
                title = "Conversation archive",
                detail = "Search imported chats",
                modifier = Modifier.weight(1f),
                onClick = { onNavigate("Conversations") }
            )
            WorkspaceTile(
                title = "People",
                detail = "Build a connected view",
                modifier = Modifier.weight(1f),
                onClick = { onNavigate("People") }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WorkspaceTile(
                title = "Relationship map",
                detail = "Explore confirmed links",
                modifier = Modifier.weight(1f),
                onClick = { onNavigate("Relationship Map") }
            )
            WorkspaceTile(
                title = "Your style",
                detail = "Communication profile",
                modifier = Modifier.weight(1f),
                onClick = { onNavigate("Communication Profile") }
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        ) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("PRIVATE BY DESIGN", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text("No cloud AI · No ad tracking · No notification reading", style = MaterialTheme.typography.titleSmall)
                Text(
                    "PhoenixOS is being built around on-device processing and explicit control over imported data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WorkspaceTile(
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 112.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
