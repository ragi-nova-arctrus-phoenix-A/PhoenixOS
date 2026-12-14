package app.socialos

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.animateContentSize
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.launch
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import app.socialos.data.ArchivedConversation
import app.socialos.data.ContactIdentity
import app.socialos.intelligence.LocalContextBundle
import app.socialos.intelligence.LocalContextEngine
import app.socialos.intelligence.ConversationMemoryIndexer
import app.socialos.intelligence.MediaContextExcerpt
import app.socialos.intelligence.OfflineReplyDraftEngine
import app.socialos.intelligence.ReplyDraft
import app.socialos.intelligence.LocalReplyParser
import app.socialos.intelligence.LocalModelPromptBuilder
import app.socialos.intelligence.ReplyLanguagePreference
import app.socialos.intelligence.LocalModelProviderRegistry
import app.socialos.intelligence.LocalModelStore
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun LocalAiHomeScreen(onImportHistory: () -> Unit, onNavigate: (String) -> Unit) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val localModelRuntime = remember(context) { LocalModelProviderRegistry.createRuntime(context.applicationContext, "google-litert-lm") }
    val localModelState by localModelRuntime.state.collectAsState()
    var importedModel by remember(context) { mutableStateOf(LocalModelStore.importedModel(context)) }
    var modelImportStatus by remember { mutableStateOf(if (importedModel != null) "Previously imported local model found." else "No model imported yet.") }
    var modelImporting by remember { mutableStateOf(false) }
    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            modelImporting = true
            modelImportStatus = "Importing model into private app storage…"
            try {
                val file = LocalModelStore.importModel(context, uri)
                importedModel = file
                modelImportStatus = "Model imported. It has not been loaded into memory yet."
            } catch (error: Exception) {
                modelImportStatus = error.message ?: "Model import failed."
            } finally {
                modelImporting = false
            }
        }
    }
    DisposableEffect(localModelRuntime) {
        onDispose { localModelRuntime.close() }
    }
    var conversations by remember { mutableStateOf<List<ArchivedConversation>>(emptyList()) }
    var contacts by remember { mutableStateOf<List<ContactIdentity>>(emptyList()) }
    var selectedContact by remember { mutableStateOf<ContactIdentity?>(null) }
    var contactMenuOpen by remember { mutableStateOf(false) }
    var selectedConversation by remember { mutableStateOf<ArchivedConversation?>(null) }
    var conversationMenuOpen by remember { mutableStateOf(false) }
    var focus by remember { mutableStateOf("") }
    var replyLanguage by remember { mutableStateOf(ReplyLanguagePreference.FOLLOW_REQUEST) }
    var replyLanguageMenuOpen by remember { mutableStateOf(false) }
    var contextBundle by remember { mutableStateOf<LocalContextBundle?>(null) }
    var contextStatus by remember { mutableStateOf("Choose an archived conversation to prepare local context.") }
    var preparing by remember { mutableStateOf(false) }
    var replyDrafts by remember { mutableStateOf<List<ReplyDraft>>(emptyList()) }
    var replyStatus by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val loaded = DatabaseAccess.scope.withAccess {
            val db = LocalDatabase.get(context)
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
            modifier = Modifier.fillMaxWidth().animateContentSize(),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF080D19),
            tonalElevation = 3.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF10182B), Color(0xFF080D19), Color(0xFF241A20))
                        )
                    )
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.phoenixos_brand_art),
                        contentDescription = "PhoenixOS phoenix emblem",
                        modifier = Modifier.size(58.dp),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("PHOENIXOS", style = MaterialTheme.typography.labelMedium, color = Color(0xFFFFC34D), fontWeight = FontWeight.Bold)
                        Text("Private. On-device. Yours.", style = MaterialTheme.typography.bodySmall, color = Color(0xFFD1D8E8))
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Your conversations,", style = MaterialTheme.typography.headlineSmall, color = Color(0xFFF4F5FA), fontWeight = FontWeight.Medium)
                    Text("understood.", style = MaterialTheme.typography.headlineMedium, color = Color(0xFFFFC34D), fontWeight = FontWeight.Bold)
                }
                Text(
                    "A private space to make sense of the people and conversations that matter.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFFD1D8E8)
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF171F32),
                    contentColor = Color(0xFFF4F5FA)
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("✦  LOCAL AI", style = MaterialTheme.typography.labelLarge, color = Color(0xFFFFC34D), fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Surface(shape = RoundedCornerShape(50), color = Color(0xFF164C3C)) {
                                Text(
                                    if (localModelState.ready) "● Ready" else if (localModelState.loading) "● Loading" else "● On-device",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF9CE8B8)
                                )
                            }
                        }
                        Text(
                            if (localModelState.ready) "Your local model is ready. Prepare a conversation to explore its context and draft replies."
                            else "Import a compatible model to generate replies entirely on this device. Your archive stays private.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFD1D8E8)
                        )
                        Button(onClick = onImportHistory, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                            Text("Bring in conversation history")
                        }
                        Text(
                            "Nothing is uploaded. No cloud AI. No ad tracking.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFABB6CB)
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth().animateContentSize(),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF10182B),
            tonalElevation = 1.dp
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("▥", color = Color(0xFFFFC34D), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.width(10.dp))
                    Text("YOUR CONTEXT", color = Color(0xFFF4F5FA), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Recent conversations", color = Color(0xFFABB6CB), style = MaterialTheme.typography.bodySmall)
                        Text(conversations.size.toString(), color = Color(0xFFF4F5FA), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("People profiles", color = Color(0xFFABB6CB), style = MaterialTheme.typography.bodySmall)
                        Text(contacts.size.toString(), color = Color(0xFFF4F5FA), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text("Counts reflect only information you have imported or added to PhoenixOS.", color = Color(0xFFABB6CB), style = MaterialTheme.typography.labelSmall)
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ON-DEVICE MODEL", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text(
                    "Choose a .litertlm model file from your device. PhoenixOS does not download models or send conversation data anywhere.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = { modelPicker.launch(arrayOf("*/*")) },
                    enabled = !modelImporting && !localModelState.loading && !localModelState.ready,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (modelImporting) "Importing…" else "Import local model file") }
                importedModel?.let { file ->
                    val modelInfo = LocalModelProviderRegistry.inspect(file)
                    Text("Stored model: ${file.name} · ${file.length() / (1024L * 1024L)} MB", style = MaterialTheme.typography.labelMedium)
                    Text(modelInfo.explanation, style = MaterialTheme.typography.labelSmall, color = if (modelInfo.compatible) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                    OutlinedButton(
                        onClick = {
                            if (LocalModelStore.removeImportedModel(context)) {
                                importedModel = null
                                modelImportStatus = "Stored model removed from this device."
                            } else {
                                modelImportStatus = "Could not remove the stored model file."
                            }
                        },
                        enabled = !localModelState.ready && !localModelState.loading && !modelImporting,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Remove stored model") }
                    Button(
                        onClick = {
                            scope.launch {
                                modelImportStatus = "Loading model on the CPU… This may take several seconds."
                                try {
                                    localModelRuntime.load(file)
                                    modelImportStatus = if (localModelRuntime.state.value.ready) "Model loaded and ready for local generation." else localModelRuntime.state.value.error ?: "Model could not be loaded."
                                } catch (error: Exception) {
                                    modelImportStatus = error.message ?: "Model could not be loaded."
                                }
                            }
                        },
                        enabled = modelInfo.compatible && !localModelState.loading && !localModelState.ready,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (localModelState.loading) "Loading…" else if (localModelState.ready) "Model ready" else "Load model into memory") }
                }
                Text(modelImportStatus, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                localModelState.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (localModelState.ready) {
                    Text("Loaded using CPU inference. Model memory is released when you leave this screen.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                localModelRuntime.unload()
                                modelImportStatus = "Model unloaded; its memory has been released."
                            }
                        },
                        enabled = !localModelState.generating,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Unload model and free memory") }
                }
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
                Box {
                    OutlinedButton(
                        onClick = { replyLanguageMenuOpen = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Reply language: " + when (replyLanguage) {
                            ReplyLanguagePreference.FOLLOW_REQUEST -> "Follow my request (English by default)"
                            ReplyLanguagePreference.ENGLISH -> "English"
                            ReplyLanguagePreference.HINGLISH -> "Hinglish"
                            ReplyLanguagePreference.HINDI -> "Hindi"
                        })
                    }
                    DropdownMenu(expanded = replyLanguageMenuOpen, onDismissRequest = { replyLanguageMenuOpen = false }) {
                        DropdownMenuItem(text = { Text("Follow my request (English by default)") }, onClick = { replyLanguage = ReplyLanguagePreference.FOLLOW_REQUEST; replyLanguageMenuOpen = false })
                        DropdownMenuItem(text = { Text("English") }, onClick = { replyLanguage = ReplyLanguagePreference.ENGLISH; replyLanguageMenuOpen = false })
                        DropdownMenuItem(text = { Text("Hinglish") }, onClick = { replyLanguage = ReplyLanguagePreference.HINGLISH; replyLanguageMenuOpen = false })
                        DropdownMenuItem(text = { Text("Hindi") }, onClick = { replyLanguage = ReplyLanguagePreference.HINDI; replyLanguageMenuOpen = false })
                    }
                }
                Text(
                    "English is the default. An explicit language request in your focus note is followed for that reply; you can also choose a language above.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        val person = selectedContact ?: return@Button
                        scope.launch {
                            preparing = true
                            replyDrafts = emptyList()
                            replyStatus = ""
                            try {
                                if (localModelState.ready) localModelRuntime.resetConversation()
                                contextStatus = "Preparing this person's linked history across chats…"
                                val sourceData = DatabaseAccess.scope.withAccess {
                                    val db = LocalDatabase.get(context)
                                    db.archiveDao().linkedParticipants().filter { it.contactId == person.contactId } to
                                        db.messageDao().contextMessagesForContact(person.contactId, 160)
                                }
                                val links = sourceData.first
                                val recent = sourceData.second
                                val retrievalFocus = focus.ifBlank { recent.firstOrNull { !it.isOutgoing }?.body.orEmpty() }
                                val focusTerms = ConversationMemoryIndexer.expandQueryTerms(retrievalFocus).take(24)
                                val signalTypes = ConversationMemoryIndexer.signalTypesForQuery(retrievalFocus)
                                var indexedTotal = 0
                                links.map { it.conversationKey }.distinct().forEach { key ->
                                    val memory = ConversationMemoryIndexer.indexConversation(context, key)
                                    indexedTotal += memory.totalIndexed
                                }
                                val historical = DatabaseAccess.scope.withAccess {
                                    val db = LocalDatabase.get(context)
                                    val archive = db.archiveDao()
                                    val historicalIds = mutableListOf<Long>()
                                    links.map { it.conversationKey }.distinct().forEach { key ->
                                        if (focusTerms.isNotEmpty()) {
                                            historicalIds += archive.conversationMemoryEvidenceForTerms(key, focusTerms, 16).map { it.messageId }
                                        }
                                        if (signalTypes.isNotEmpty()) {
                                            historicalIds += archive.conversationMemorySignalsForTypes(key, signalTypes, 12).map { it.messageId }
                                        }
                                    }
                                    val allowedSenders = links.map { it.conversationKey to it.senderLabel }.toSet()
                                    if (historicalIds.isEmpty()) emptyList() else
                                        db.messageDao().messagesByIds(historicalIds.distinct()).filter {
                                            it.isOutgoing || (it.conversationKey to it.sender) in allowedSenders
                                        }
                                }
                                val selected = LocalContextEngine.build(recent + historical, retrievalFocus, maxMessages = 32, maxCharacters = 8_000)
                                val media = if (selected.messages.isEmpty()) emptyList() else DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao().mediaContextForMessages(selected.messages.map { it.id })
                                }
                                val withMedia = selected.copy(mediaContext = media.distinctBy { it.attachmentId }.take(6).map {
                                    MediaContextExcerpt(it.senderLabel, it.mimeType, it.category, it.description, it.transcript)
                                })
                                val bundle = withMedia
                                contextBundle = bundle
                                contextStatus = if (bundle.messages.isEmpty()) {
                                    "No messages found for this person. Check that their sender labels are linked in People."
                                } else {
                                    "Indexed " + indexedTotal + " messages across linked full histories. Prepared " + bundle.messages.size + " relevant/recent messages across " + bundle.messages.map { it.conversationKey }.distinct().size + " linked conversations."
                                }
                            } catch (error: Exception) {
                                contextBundle = null
                                contextStatus = error.message ?: "Couldn't prepare this person's conversation context."
                            } finally {
                                preparing = false
                            }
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
                            replyDrafts = emptyList()
                            replyStatus = ""
                            try {
                                if (localModelState.ready) localModelRuntime.resetConversation()
                                contextStatus = "Preparing context locally…"
                                val memory = ConversationMemoryIndexer.indexConversation(context, chosen.conversationKey)
                                val recent = DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).messageDao().contextMessages(chosen.conversationKey, 120)
                                }
                                val retrievalFocus = focus.ifBlank { recent.firstOrNull { !it.isOutgoing }?.body.orEmpty() }
                                val focusTerms = ConversationMemoryIndexer.expandQueryTerms(retrievalFocus).take(24)
                                val signalTypes = ConversationMemoryIndexer.signalTypesForQuery(retrievalFocus)
                                val historical = DatabaseAccess.scope.withAccess {
                                    val db = LocalDatabase.get(context)
                                    val evidence = if (focusTerms.isEmpty()) emptyList() else db.archiveDao().conversationMemoryEvidenceForTerms(chosen.conversationKey, focusTerms, 32)
                                    val signalEvidence = if (signalTypes.isEmpty()) emptyList() else db.archiveDao().conversationMemorySignalsForTypes(chosen.conversationKey, signalTypes, 24)
                                    val historicalIds = (evidence.map { it.messageId } + signalEvidence.map { it.messageId }).distinct()
                                    if (historicalIds.isEmpty()) emptyList() else db.messageDao().messagesByIds(historicalIds)
                                }
                                val selected = LocalContextEngine.build(recent + historical, retrievalFocus, maxMessages = 32, maxCharacters = 8_000)
                                val media = if (selected.messages.isEmpty()) emptyList() else DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao().mediaContextForMessages(selected.messages.map { it.id })
                                }
                                val withMedia = selected.copy(
                                    topicHints = (selected.topicHints + memory.topicSignals.map { it.term } + signalTypes.map { "candidate:$it" }).distinct().take(8),
                                    mediaContext = media.distinctBy { it.attachmentId }.take(6).map {
                                        MediaContextExcerpt(it.senderLabel, it.mimeType, it.category, it.description, it.transcript)
                                    }
                                )
                                val bundle = withMedia
                                contextBundle = bundle
                                contextStatus = if (bundle.messages.isEmpty()) "No usable messages found in this conversation." else
                                    "Indexed ${memory.totalIndexed} messages across the full imported history; added ${memory.processedThisRun} new messages this pass. Prepared ${bundle.messages.size} relevant/recent messages from ${bundle.totalAvailable} candidates."
                            } catch (error: Exception) {
                                contextBundle = null
                                contextStatus = error.message ?: "Couldn't prepare this conversation's context."
                            } finally {
                                preparing = false
                            }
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
                    if (bundle.mediaContext.isNotEmpty()) {
                        Text("Analysed media linked to these messages", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        bundle.mediaContext.forEach { media ->
                            Text("${media.senderLabel} · ${media.mimeType}: ${media.description}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    bundle.messages.takeLast(8).forEach { message ->
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp)) {
                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(if (message.isOutgoing) "You" else message.sender, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(message.body, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    val latestIncoming = LocalModelPromptBuilder.latestIncomingMessage(bundle.messages)
                    Button(
                        onClick = {
                            scope.launch {
                                try {
                                    localModelRuntime.resetConversation()
                                    localModelRuntime.generate(LocalModelPromptBuilder.buildReplyPrompt(bundle.messages, focus, bundle.mediaContext, replyLanguage))
                                } catch (error: Exception) {
                                    modelImportStatus = error.message ?: "Local generation failed."
                                }
                            }
                        },
                        enabled = latestIncoming != null && localModelState.ready && !localModelState.generating,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (localModelState.generating) "Generating on device…" else "Generate three replies with local AI") }
                    val localAiDrafts = remember(localModelState.response) { LocalReplyParser.parse(localModelState.response) }
                    if (localModelState.response.isNotBlank()) {
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("LOCAL AI DRAFTS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                if (localAiDrafts.size == 3) {
                                    localAiDrafts.forEach { draft ->
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(draft.style.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                            Text(draft.text, style = MaterialTheme.typography.bodyMedium)
                                            TextButton(onClick = { clipboardManager.setText(AnnotatedString(draft.text)) }) {
                                                Text("Copy reply")
                                            }
                                        }
                                    }
                                } else {
                                    Text("The model response did not contain all three labelled options. Raw output:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(localModelState.response, style = MaterialTheme.typography.bodyMedium)
                                }
                                Text("Generated on this device. Review and edit before using; nothing is sent.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Button(
                        onClick = {
                            replyDrafts = latestIncoming?.let { OfflineReplyDraftEngine.create(it.body) }.orEmpty()
                            replyStatus = if (replyDrafts.isEmpty()) "No incoming message is available in this context window." else "Starter drafts based on the latest incoming message."
                        },
                        enabled = latestIncoming != null,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Use simple offline fallback starters") }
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
                    Text("Rule-based fallback drafts, not AI-generated. Edit before using; nothing is sent.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
