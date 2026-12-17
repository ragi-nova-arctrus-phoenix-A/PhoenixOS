package app.socialos

import android.content.Context
import java.text.DateFormat
import java.util.Date

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import app.socialos.data.ArchivedConversation
import app.socialos.data.ContactIdentity
import app.socialos.intelligence.LocalContextBundle
import app.socialos.intelligence.LocalContextEngine
import app.socialos.intelligence.ContextPreviewWindow
import app.socialos.intelligence.ContextMessageDirection
import app.socialos.intelligence.ConversationMemoryIndexer
import app.socialos.intelligence.ConversationMemoryIndexStage
import app.socialos.intelligence.MediaContextExcerpt
import app.socialos.intelligence.OfflineReplyDraftEngine
import app.socialos.intelligence.ReplyDraft
import app.socialos.intelligence.ReplyDraftCopyFormatter
import app.socialos.intelligence.LocalReplyParser
import app.socialos.intelligence.LocalModelPromptBuilder
import app.socialos.intelligence.ReplyLanguagePreference
import app.socialos.intelligence.PersonContextPreference
import app.socialos.intelligence.ReplyLanguagePreferenceCodec
import app.socialos.intelligence.LocalModelRuntimeAdapter
import app.socialos.intelligence.CommunicationStyleProfile
import app.socialos.intelligence.LocalModelProviderRegistry
import app.socialos.intelligence.LocalModelStore
import app.socialos.intelligence.LatestOperationGuard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun LocalAiHomeScreen(
    localModelRuntime: LocalModelRuntimeAdapter,
    styleProfile: CommunicationStyleProfile? = null,
    onImportHistory: () -> Unit,
    onNavigate: (String) -> Unit,
    initialContactId: String? = null,
    onInitialContactConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val localModelState by localModelRuntime.state.collectAsState()
    var conversations by remember { mutableStateOf<List<ArchivedConversation>>(emptyList()) }
    var contacts by remember { mutableStateOf<List<ContactIdentity>>(emptyList()) }
    var workspaceLoading by remember { mutableStateOf(true) }
    var workspaceLoadError by remember { mutableStateOf<String?>(null) }
    var workspaceLoadAttempt by remember { mutableIntStateOf(0) }
    var selectedContact by remember { mutableStateOf<ContactIdentity?>(null) }
    var contactMenuOpen by remember { mutableStateOf(false) }
    var selectedConversation by remember { mutableStateOf<ArchivedConversation?>(null) }
    var conversationMenuOpen by remember { mutableStateOf(false) }
    var conversationSearch by rememberSaveable { mutableStateOf("") }
    var contactSearch by rememberSaveable { mutableStateOf("") }
    var focus by remember { mutableStateOf("") }
    val languagePreferences = remember(context) {
        context.getSharedPreferences("phoenixos_ai", Context.MODE_PRIVATE)
    }
    var replyLanguage by rememberSaveable {
        mutableStateOf(
            ReplyLanguagePreferenceCodec.decode(
                languagePreferences.getString(ReplyLanguagePreferenceCodec.STORAGE_KEY, null)
            )
        )
    }
    var replyLanguageMenuOpen by remember { mutableStateOf(false) }
    var contextBundle by remember { mutableStateOf<LocalContextBundle?>(null) }
    var showAllContextMessages by rememberSaveable { mutableStateOf(false) }
    var contextMessageQuery by rememberSaveable { mutableStateOf("") }
    var contextMessageDirection by rememberSaveable { mutableStateOf(ContextMessageDirection.ALL) }
    var contextStatus by remember { mutableStateOf("Choose an archived conversation to prepare local context.") }
    var preparing by remember { mutableStateOf(false) }
    val contextPreparationGuard = remember { LatestOperationGuard() }
    var contextPreparationJob by remember { mutableStateOf<Job?>(null) }
    var indexingProgress by remember { mutableStateOf("") }
    var replyDrafts by remember { mutableStateOf<List<ReplyDraft>>(emptyList()) }
    var editedReplyTexts by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var replyStatus by remember { mutableStateOf("") }
    var replyGenerationJob by remember { mutableStateOf<Job?>(null) }
    var replyRequestInProgress by remember { mutableStateOf(false) }
    var replyContextRevision by remember { mutableStateOf(0) }
    var generatedForRevision by remember { mutableStateOf(-1) }
    val setupProgress = localAiSetupProgress(
        conversationCount = conversations.size,
        peopleCount = contacts.size,
        modelReady = localModelState.ready
    )

    fun invalidateReplyContext() {
        replyContextRevision += 1
        replyGenerationJob?.cancel()
        replyGenerationJob = null
        replyRequestInProgress = false
        replyDrafts = emptyList()
        replyStatus = ""
    }

    fun clearContextSelection() {
        selectedConversation = null
        selectedContact = null
        invalidateReplyContext()
        contextPreparationJob?.cancel()
        contextPreparationJob = null
        contextPreparationGuard.invalidate()
        preparing = false
        indexingProgress = ""
        contextBundle = null
        contextStatus = "Choose an archived conversation to prepare local context."
        focus = ""
    }

    fun selectReplyLanguage(preference: ReplyLanguagePreference) {
        if (replyLanguage != preference) {
            replyLanguage = preference
            languagePreferences.edit()
                .putString(ReplyLanguagePreferenceCodec.STORAGE_KEY, ReplyLanguagePreferenceCodec.encode(preference))
                .apply()
            invalidateReplyContext()
            replyStatus = "Reply language changed. Generate new drafts to apply it."
        }
        replyLanguageMenuOpen = false
    }

    LaunchedEffect(workspaceLoadAttempt) {
        workspaceLoading = true
        workspaceLoadError = null
        try {
            val loaded = DatabaseAccess.scope.withAccess {
                val db = LocalDatabase.get(context)
                db.archiveDao().conversations() to db.archiveDao().contacts()
            }
            conversations = loaded.first
            contacts = loaded.second
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            workspaceLoadError = error.message?.takeIf { it.isNotBlank() }
                ?: "PhoenixOS could not load your saved workspace."
        } finally {
            workspaceLoading = false
        }
    }
    LaunchedEffect(initialContactId, contacts) {
        val target = initialContactId?.let { id -> contacts.firstOrNull { it.contactId == id } }
        if (target != null) {
            selectedContact = target
            selectedConversation = null
            invalidateReplyContext()
            contextPreparationJob?.cancel()
            contextPreparationJob = null
            contextPreparationGuard.invalidate()
            preparing = false
            indexingProgress = ""
            contextBundle = null
            contextStatus = "Person selected from their profile. Prepare context to review their linked conversations."
            replyDrafts = emptyList()
            replyStatus = ""
            onInitialContactConsumed()
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().animateContentSize(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surfaceVariant)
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
                        Text("PHOENIXOS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Text("Your social world, understood.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Your conversations,", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                    Text("understood.", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Explore the people, patterns and conversations that shape your social world.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("✦  LOCAL AI", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (localModelState.loading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(12.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    Text(
                                        if (localModelState.ready) "Ready" else if (localModelState.loading) "Loading" else "On-device",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                        Text(
                            if (localModelState.ready) "Your local model is ready. Prepare a conversation to explore its context and draft replies."
                            else if (localModelState.loading) "Your local model is loading. You can keep exploring the rest of your workspace."
                            else "Choose or switch your local model in Settings to prepare context and draft replies.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onImportHistory, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                            Text("Bring in conversation history")
                        }
                        Text(
                            "Your conversations, people and context in one workspace.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth().animateContentSize(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 1.dp
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("▥", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.width(10.dp))
                    Text("YOUR CONTEXT", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                AnimatedVisibility(
                    visible = workspaceLoading,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text("Loading your saved conversations and people…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                AnimatedVisibility(
                    visible = !workspaceLoading && workspaceLoadError != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            workspaceLoadError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        OutlinedButton(onClick = { workspaceLoadAttempt += 1 }) {
                            Text("Try again")
                        }
                    }
                }
                AnimatedVisibility(
                    visible = !workspaceLoading && workspaceLoadError == null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Recent conversations", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                Text(conversations.size.toString(), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("People profiles", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                Text(contacts.size.toString(), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Text("Counts reflect only information you have imported or added to PhoenixOS.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !workspaceLoading && workspaceLoadError == null && !setupProgress.isComplete,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().animateContentSize(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("GETTING STARTED", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            Text("Your workspace", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            "${setupProgress.completedSteps} of ${setupProgress.totalSteps} ready",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        "A few quick steps make PhoenixOS more useful. You can complete them in any order.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LocalAiSetupStepRow(
                        title = "Import conversation history",
                        detail = "Bring in a chat export stored on this device.",
                        complete = setupProgress.conversationsImported,
                        actionLabel = "Import",
                        onClick = onImportHistory
                    )
                    LocalAiSetupStepRow(
                        title = "Link people",
                        detail = "Create profiles and confirm sender labels across chats.",
                        complete = setupProgress.peopleLinked,
                        actionLabel = "Open People",
                        onClick = { onNavigate("People") }
                    )
                    LocalAiSetupStepRow(
                        title = "Load your local model",
                        detail = "Choose and load an on-device model from Settings.",
                        complete = setupProgress.localModelReady,
                        actionLabel = "Open Settings",
                        onClick = { onNavigate("Settings") }
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("MODEL CONTROLS ARE IN SETTINGS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text("Import, switch, load, unload, or remove your local model from Settings. The selected model remains available while you move between app sections.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = { onNavigate("Settings") }, modifier = Modifier.fillMaxWidth()) {
                    Text("Open model settings")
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
                Text("Choose a conversation or person, prepare context, then review reply suggestions before using them.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                AnimatedVisibility(
                    visible = selectedConversation != null || selectedContact != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().animateContentSize(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.58f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    if (selectedContact != null) "PERSON THREAD" else "ACTIVE CONVERSATION",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    selectedContact?.displayName ?: selectedConversation?.displayLabel.orEmpty(),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Text(
                                    if (selectedContact != null) "Uses only sender labels you have explicitly linked."
                                    else "Reply context will be prepared from this imported conversation.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { clearContextSelection() }) {
                                Text("Clear")
                            }
                        }
                    }
                }
                Box {
                    OutlinedButton(onClick = { conversationSearch = ""; conversationMenuOpen = true }, modifier = Modifier.fillMaxWidth(), enabled = conversations.isNotEmpty()) {
                        Text(selectedConversation?.displayLabel ?: if (conversations.isEmpty()) "No imported conversations yet" else "Choose a conversation")
                    }
                    DropdownMenu(expanded = conversationMenuOpen, onDismissRequest = { conversationMenuOpen = false }) {
                        if (selectedConversation != null) {
                            DropdownMenuItem(
                                text = { Text("Clear selected conversation") },
                                onClick = {
                                    clearContextSelection()
                                    conversationMenuOpen = false
                                }
                            )
                        }
                        OutlinedTextField(
                            value = conversationSearch,
                            onValueChange = { conversationSearch = it },
                            modifier = Modifier.padding(horizontal = 12.dp).widthIn(min = 240.dp, max = 320.dp),
                            singleLine = true,
                            label = { Text("Search conversations") }
                        )
                        val matchingConversations = conversations.filter {
                            it.displayLabel.contains(conversationSearch.trim(), ignoreCase = true)
                        }
                        DropdownMenuItem(
                            text = { Text("${matchingConversations.size} of ${conversations.size} conversations") },
                            onClick = { conversationSearch = "" },
                            enabled = false
                        )
                        if (conversationSearch.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text("Clear search") },
                                onClick = { conversationSearch = "" }
                            )
                        }
                        if (matchingConversations.isEmpty()) {
                            DropdownMenuItem(text = { Text("No matching conversations") }, onClick = { conversationSearch = "" }, enabled = false)
                        }
                        matchingConversations.forEach { conversation ->
                            DropdownMenuItem(
                                text = { Text(conversation.displayLabel) },
                                onClick = {
                                    selectedConversation = conversation
                                    selectedContact = null
                                    invalidateReplyContext()
                                    contextPreparationJob?.cancel()
                                    contextPreparationJob = null
                                    contextPreparationGuard.invalidate()
                                    preparing = false
                                    indexingProgress = ""
                                    contextStatus = "Choose an archived conversation to prepare local context."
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
                    OutlinedButton(onClick = { contactSearch = ""; contactMenuOpen = true }, modifier = Modifier.fillMaxWidth(), enabled = contacts.isNotEmpty()) {
                        Text(selectedContact?.displayName ?: if (contacts.isEmpty()) "No manually linked people yet" else "Choose a person across chats")
                    }
                    DropdownMenu(expanded = contactMenuOpen, onDismissRequest = { contactMenuOpen = false }) {
                        if (selectedContact != null) {
                            DropdownMenuItem(
                                text = { Text("Clear selected person") },
                                onClick = {
                                    clearContextSelection()
                                    contactMenuOpen = false
                                }
                            )
                        }
                        OutlinedTextField(
                            value = contactSearch,
                            onValueChange = { contactSearch = it },
                            modifier = Modifier.padding(horizontal = 12.dp).widthIn(min = 240.dp, max = 320.dp),
                            singleLine = true,
                            label = { Text("Search people") }
                        )
                        val matchingContacts = contacts.filter {
                            it.displayName.contains(contactSearch.trim(), ignoreCase = true)
                        }
                        DropdownMenuItem(
                            text = { Text("${matchingContacts.size} of ${contacts.size} people") },
                            onClick = { contactSearch = "" },
                            enabled = false
                        )
                        if (contactSearch.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text("Clear search") },
                                onClick = { contactSearch = "" }
                            )
                        }
                        if (matchingContacts.isEmpty()) {
                            DropdownMenuItem(text = { Text("No matching people") }, onClick = { contactSearch = "" }, enabled = false)
                        }
                        matchingContacts.forEach { person ->
                            DropdownMenuItem(
                                text = { Text(person.displayName) },
                                onClick = {
                                    selectedContact = person
                                    selectedConversation = null
                                    invalidateReplyContext()
                                    contextPreparationJob?.cancel()
                                    contextPreparationJob = null
                                    contextPreparationGuard.invalidate()
                                    preparing = false
                                    indexingProgress = ""
                                    contextStatus = "Choose an archived conversation to prepare local context."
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
                    onValueChange = {
                        if (it != focus) {
                            invalidateReplyContext()
                            contextPreparationJob?.cancel()
                            contextPreparationJob = null
                            contextPreparationGuard.invalidate()
                            preparing = false
                            indexingProgress = ""
                            contextBundle = null
                            replyDrafts = emptyList()
                            replyStatus = ""
                            contextStatus = "Focus changed. Prepare context again to use the new focus."
                        }
                        focus = it
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("What are you focusing on?") },
                    placeholder = { Text("e.g. weekend plans, an earlier question…") },
                    singleLine = true
                )
                Box {
                    OutlinedButton(onClick = { replyLanguageMenuOpen = true }) {
                        Text("Reply language: ${if (replyLanguage == ReplyLanguagePreference.ENGLISH) "English (default)" else "Hinglish"}")
                    }
                    DropdownMenu(
                        expanded = replyLanguageMenuOpen,
                        onDismissRequest = { replyLanguageMenuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("English (default)") },
                            onClick = { selectReplyLanguage(ReplyLanguagePreference.ENGLISH) }
                        )
                        DropdownMenuItem(
                            text = { Text("Hinglish") },
                            onClick = { selectReplyLanguage(ReplyLanguagePreference.HINGLISH) }
                        )
                    }
                }
                Text(
                    "Understands Hindi and Devanagari input. Replies default to English; choose Hinglish when you want it.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val trustedStyleMessages = styleProfile?.messageCount ?: 0
                Text(
                    if (trustedStyleMessages >= 5) {
                        "Personal writing-style guide active · based on $trustedStyleMessages outgoing messages you approved. Only aggregate style signals are used."
                    } else {
                        "Personal writing-style guide not active yet · approve at least 5 outgoing messages in Communication Profile to enable it."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        val person = selectedContact ?: return@Button
                        invalidateReplyContext()
                        contextBundle = null
                        contextPreparationJob?.cancel()
                        val operationToken = contextPreparationGuard.begin()
                        contextPreparationJob = scope.launch {
                            preparing = true
                            replyDrafts = emptyList()
                            replyStatus = ""
                            try {
                                indexingProgress = "Starting local indexing…"
                                contextStatus = "Preparing this person's linked history across chats…"
                                val sourceData = DatabaseAccess.scope.withAccess {
                                    val db = LocalDatabase.get(context)
                                    db.archiveDao().linkedParticipants().filter { it.contactId == person.contactId } to
                                        db.messageDao().contextMessagesForContact(person.contactId, 160)
                                }
                                if (!contextPreparationGuard.isCurrent(operationToken)) return@launch
                                val links = sourceData.first
                                val recent = sourceData.second
                                val retrievalFocus = focus.ifBlank { recent.firstOrNull { !it.isOutgoing }?.body.orEmpty() }
                                val focusTerms = ConversationMemoryIndexer.expandQueryTerms(retrievalFocus).take(24)
                                val signalTypes = ConversationMemoryIndexer.signalTypesForQuery(retrievalFocus)
                                var indexedTotal = 0
                                val conversationKeys = links.map { it.conversationKey }.distinct()
                                conversationKeys.forEachIndexed { conversationIndex, key ->
                                    if (contextPreparationGuard.isCurrent(operationToken)) {
                                        indexingProgress = "Conversation ${conversationIndex + 1}/${conversationKeys.size}: starting…"
                                    }
                                    val memory = ConversationMemoryIndexer.indexConversation(context, key) { progress ->
                                        val stage = when (progress.stage) {
                                            ConversationMemoryIndexStage.KEYWORDS -> "Extracting keywords"
                                            ConversationMemoryIndexStage.SIGNALS -> "Checking plans, dates and commitments"
                                        }
                                        if (contextPreparationGuard.isCurrent(operationToken)) {
                                            indexingProgress = "Conversation ${conversationIndex + 1}/${conversationKeys.size}: $stage · ${progress.processedMessages} messages"
                                        }
                                    }
                                    indexedTotal += memory.totalIndexed
                                }
                                if (!contextPreparationGuard.isCurrent(operationToken)) return@launch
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
                                if (!contextPreparationGuard.isCurrent(operationToken)) return@launch
                                val selected = LocalContextEngine.build(recent + historical, retrievalFocus, maxMessages = 32, maxCharacters = 8_000)
                                val personPreferences = context.getSharedPreferences("phoenixos_ai", Context.MODE_PRIVATE)
                                val includePersonContext = PersonContextPreference.decode(
                                    if (personPreferences.contains(PersonContextPreference.STORAGE_KEY)) personPreferences.getBoolean(PersonContextPreference.STORAGE_KEY, true) else null
                                )
                                val personContext = if (!includePersonContext) emptyList() else DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao().promptInsightsForContact(person.contactId)
                                }
                                val media = if (selected.messages.isEmpty()) emptyList() else DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao().mediaContextForMessages(selected.messages.map { it.id })
                                }
                                if (!contextPreparationGuard.isCurrent(operationToken)) return@launch
                                val withMedia = selected.copy(
                                    mediaContext = media.distinctBy { it.attachmentId }.take(6).map {
                                        MediaContextExcerpt(it.senderLabel, it.mimeType, it.category, it.description, it.transcript)
                                    },
                                    personInsights = personContext
                                )
                                val bundle = withMedia
                                if (contextPreparationGuard.isCurrent(operationToken)) {
                                    showAllContextMessages = false
                                    contextMessageQuery = ""
                                    contextMessageDirection = ContextMessageDirection.ALL
                                    contextBundle = bundle
                                    contextStatus = if (bundle.messages.isEmpty()) {
                                    "No messages found for this person. Check that their sender labels are linked in People."
                                } else {
                                    "Indexed " + indexedTotal + " messages across linked full histories. Prepared " + bundle.messages.size + " relevant/recent messages across " + bundle.messages.map { it.conversationKey }.distinct().size + " linked conversations."
                                    }
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                if (contextPreparationGuard.isCurrent(operationToken)) {
                                    contextBundle = null
                                    contextStatus = error.message ?: "Couldn't prepare this person's conversation context."
                                }
                            } finally {
                                if (contextPreparationGuard.isCurrent(operationToken)) {
                                    preparing = false
                                    contextPreparationJob = null
                                }
                            }
                        }
                    },
                    enabled = selectedContact != null && !preparing,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (preparing) "Preparing…" else "Prepare cross-chat person context") }
                Button(
                    onClick = {
                        val chosen = selectedConversation ?: return@Button
                        invalidateReplyContext()
                        contextBundle = null
                        contextPreparationJob?.cancel()
                        val operationToken = contextPreparationGuard.begin()
                        contextPreparationJob = scope.launch {
                            preparing = true
                            replyDrafts = emptyList()
                            replyStatus = ""
                            try {
                                indexingProgress = "Starting local indexing…"
                                contextStatus = "Preparing context locally…"
                                val memory = ConversationMemoryIndexer.indexConversation(context, chosen.conversationKey) { progress ->
                                    val stage = when (progress.stage) {
                                        ConversationMemoryIndexStage.KEYWORDS -> "Extracting keywords"
                                        ConversationMemoryIndexStage.SIGNALS -> "Checking plans, dates and commitments"
                                    }
                                    if (contextPreparationGuard.isCurrent(operationToken)) {
                                        indexingProgress = "$stage · ${progress.processedMessages} messages"
                                    }
                                }
                                if (!contextPreparationGuard.isCurrent(operationToken)) return@launch
                                val recent = DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).messageDao().contextMessages(chosen.conversationKey, 120)
                                }
                                if (!contextPreparationGuard.isCurrent(operationToken)) return@launch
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
                                if (!contextPreparationGuard.isCurrent(operationToken)) return@launch
                                val selected = LocalContextEngine.build(recent + historical, retrievalFocus, maxMessages = 32, maxCharacters = 8_000)
                                val media = if (selected.messages.isEmpty()) emptyList() else DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao().mediaContextForMessages(selected.messages.map { it.id })
                                }
                                if (!contextPreparationGuard.isCurrent(operationToken)) return@launch
                                val withMedia = selected.copy(
                                    topicHints = (selected.topicHints + memory.topicSignals.map { it.term } + signalTypes.map { "candidate:$it" }).distinct().take(8),
                                    mediaContext = media.distinctBy { it.attachmentId }.take(6).map {
                                        MediaContextExcerpt(it.senderLabel, it.mimeType, it.category, it.description, it.transcript)
                                    }
                                )
                                val bundle = withMedia
                                if (contextPreparationGuard.isCurrent(operationToken)) {
                                    showAllContextMessages = false
                                    contextBundle = bundle
                                    contextStatus = if (bundle.messages.isEmpty()) "No usable messages found in this conversation." else
                                        "Indexed ${memory.totalIndexed} messages across the full imported history; added ${memory.processedThisRun} new messages this pass. Prepared ${bundle.messages.size} relevant/recent messages from ${bundle.totalAvailable} candidates."
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                if (contextPreparationGuard.isCurrent(operationToken)) {
                                    contextBundle = null
                                    contextStatus = error.message ?: "Couldn't prepare this conversation's context."
                                }
                            } finally {
                                if (contextPreparationGuard.isCurrent(operationToken)) {
                                    preparing = false
                                    contextPreparationJob = null
                                }
                            }
                        }
                    },
                    enabled = selectedConversation != null && !preparing,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (preparing) "Preparing…" else "Prepare local context") }
                AnimatedVisibility(
                    visible = contextStatus.isNotBlank(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().animateContentSize(),
                        shape = RoundedCornerShape(14.dp),
                        color = when {
                            preparing -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.62f)
                            contextBundle != null -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (preparing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Text(
                                    if (contextBundle != null) "✓" else "✦",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    when {
                                        preparing -> "PREPARING CONTEXT"
                                        contextBundle != null -> "CONTEXT READY"
                                        else -> "CONTEXT STATUS"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    contextStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                if (preparing) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            indexingProgress.ifBlank { "Preparing local context…" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                contextPreparationJob?.cancel()
                                contextPreparationJob = null
                                contextPreparationGuard.invalidate()
                                preparing = false
                                indexingProgress = ""
                                contextStatus = "Context preparation cancelled. You can prepare it again."
                            }
                        ) { Text("Cancel") }
                    }
                }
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
                    if (bundle.personInsights.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("PERSON CONTEXT NOTES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            bundle.personInsights.forEach { insight ->
                                Text(
                                    (if (insight.origin == "user_confirmed") "User-confirmed · " else "Evidence-backed · ") + insight.category + ": " + insight.statement,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    val previewExpanded = showAllContextMessages || contextMessageQuery.isNotBlank()
                    val previewMessages = ContextPreviewWindow.filter(
                        ContextPreviewWindow.visible(bundle.messages, previewExpanded),
                        contextMessageQuery,
                        contextMessageDirection
                    )
                    OutlinedTextField(
                        value = contextMessageQuery,
                        onValueChange = { contextMessageQuery = it },
                        label = { Text("Search prepared messages") },
                        placeholder = { Text("Search platform, sender or message text") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = contextMessageDirection == ContextMessageDirection.ALL,
                            onClick = { contextMessageDirection = ContextMessageDirection.ALL },
                            label = { Text("All") }
                        )
                        FilterChip(
                            selected = contextMessageDirection == ContextMessageDirection.INCOMING,
                            onClick = { contextMessageDirection = ContextMessageDirection.INCOMING },
                            label = { Text("Received") }
                        )
                        FilterChip(
                            selected = contextMessageDirection == ContextMessageDirection.OUTGOING,
                            onClick = { contextMessageDirection = ContextMessageDirection.OUTGOING },
                            label = { Text("Sent") }
                        )
                    }
                    if (contextMessageQuery.isNotBlank()) {
                        Text(
                            "Search checks every message prepared for this context, including older messages outside the collapsed preview. Search and direction filters affect this preview only; all prepared messages remain available to local reply generation.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (bundle.messages.size > 8 && contextMessageQuery.isBlank()) {
                        TextButton(
                            onClick = { showAllContextMessages = !showAllContextMessages },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (showAllContextMessages) "Show only the latest 8 messages" else "Review all ${bundle.messages.size} included messages")
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())
                            .semantics { contentDescription = "Prepared conversation context messages" },
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Showing ${previewMessages.size} of ${bundle.messages.size} prepared messages · preview filters do not change the prompt.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (previewMessages.isEmpty()) {
                            Text("No prepared messages match these filters.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        previewMessages.forEach { message ->
                            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp)) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text("${message.platform.ifBlank { "Unknown platform" }} · ${if (message.isOutgoing) "You" else message.sender}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.weight(1f))
                                        Text(
                                            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(message.receivedAt)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(message.body, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    val latestIncoming = LocalModelPromptBuilder.latestIncomingMessage(bundle.messages)
                    Button(
                        onClick = {
                            replyGenerationJob?.cancel()
                            val requestRevision = replyContextRevision
                            generatedForRevision = -1
                            editedReplyTexts = emptyMap()
                            replyRequestInProgress = true
                            replyGenerationJob = scope.launch {
                                replyStatus = ""
                                try {
                                    localModelRuntime.resetConversation()
                                    if (requestRevision != replyContextRevision) return@launch
                                    generatedForRevision = requestRevision
                                    localModelRuntime.generate(LocalModelPromptBuilder.buildReplyPrompt(
                                        messages = bundle.messages,
                                        focus = focus,
                                        mediaContext = bundle.mediaContext,
                                        personInsights = bundle.personInsights,
                                        styleProfile = styleProfile,
                                        replyLanguage = replyLanguage
                                    ))
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    replyStatus = error.message ?: "Local generation failed."
                                } finally {
                                    if (requestRevision == replyContextRevision) {
                                        replyRequestInProgress = false
                                        replyGenerationJob = null
                                    }
                                }
                            }
                        },
                        enabled = latestIncoming != null && localModelState.ready &&
                            !localModelState.generating && !replyRequestInProgress,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (replyRequestInProgress || localModelState.generating) "Generating on device…" else "Generate three replies with local AI") }
                    AnimatedVisibility(visible = replyRequestInProgress || localModelState.generating, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                        TextButton(
                            onClick = {
                                replyGenerationJob?.cancel()
                                replyGenerationJob = null
                                replyRequestInProgress = false
                                generatedForRevision = -1
                                replyStatus = "Generation cancelled. Incomplete output was discarded."
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Cancel generation") }
                    }
                    val localAiDrafts = remember(localModelState.response) { LocalReplyParser.parse(localModelState.response) }
                    AnimatedVisibility(visible = generatedForRevision == replyContextRevision && localModelState.response.isNotBlank(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("LOCAL AI DRAFTS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                if (localAiDrafts.size == 3) {
                                    localAiDrafts.forEach { draft ->
                                        val editedText = editedReplyTexts[draft.style.name] ?: draft.text
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(draft.style.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                            OutlinedTextField(
                                                value = editedText,
                                                onValueChange = { value -> editedReplyTexts = editedReplyTexts + (draft.style.name to value) },
                                                modifier = Modifier.fillMaxWidth(),
                                                label = { Text("Edit ${draft.style.label.lowercase()} reply") },
                                                minLines = 2,
                                                maxLines = 6
                                            )
                                            TextButton(onClick = { clipboardManager.setText(AnnotatedString(editedText)) }, enabled = editedText.isNotBlank()) {
                                                Text("Copy edited reply")
                                            }
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            clipboardManager.setText(AnnotatedString(ReplyDraftCopyFormatter.format(localAiDrafts, editedReplyTexts)))
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Copy all three alternatives") }
                                } else if (LocalReplyParser.containsDevanagari(localModelState.response)) {
                                    Text(
                                        "The model replied using Devanagari script. PhoenixOS expects English by default or Latin-script Hinglish. Generate the replies again.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Text("The model response did not match the required three-option format. Raw output:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(localModelState.response, style = MaterialTheme.typography.bodyMedium)
                                }
                                Text("Generated on this device. Review and edit before using; nothing is sent.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Button(
                        onClick = {
                            replyDrafts = latestIncoming?.let { OfflineReplyDraftEngine.create(it.body, replyLanguage) }.orEmpty()
                            editedReplyTexts = emptyMap()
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
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val editedText = editedReplyTexts[draft.style.name] ?: draft.text
                                Text(draft.style.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                OutlinedTextField(
                                    value = editedText,
                                    onValueChange = { value -> editedReplyTexts = editedReplyTexts + (draft.style.name to value) },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("Edit this reply") },
                                    minLines = 2,
                                    maxLines = 6
                                )
                                TextButton(onClick = { clipboardManager.setText(AnnotatedString(editedText)) }, enabled = editedText.isNotBlank()) { Text("Copy edited reply") }
                            }
                        }
                    }
                    if (replyDrafts.isNotEmpty()) {
                        TextButton(onClick = {
                            clipboardManager.setText(AnnotatedString(ReplyDraftCopyFormatter.format(replyDrafts, editedReplyTexts)))
                        }, modifier = Modifier.fillMaxWidth()) { Text("Copy all three alternatives") }
                    }
                    Text("Rule-based fallback drafts, not AI-generated. Edit before using; nothing is sent.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Text("YOUR WORKSPACE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WorkspaceTile(
                icon = "▤",
                title = "Conversation archive",
                detail = "Search imported chats",
                modifier = Modifier.weight(1f),
                onClick = { onNavigate("Conversations") }
            )
            WorkspaceTile(
                icon = "◎",
                title = "People",
                detail = "Build a connected view",
                modifier = Modifier.weight(1f),
                onClick = { onNavigate("People") }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WorkspaceTile(
                icon = "⌘",
                title = "Relationship map",
                detail = "Explore confirmed links",
                modifier = Modifier.weight(1f),
                onClick = { onNavigate("Relationship Map") }
            )
            WorkspaceTile(
                icon = "✧",
                title = "Your style",
                detail = "Communication profile",
                modifier = Modifier.weight(1f),
                onClick = { onNavigate("Communication Profile") }
            )
        }

    }
}


@Composable
internal fun LocalModelSettingsCard(localModelRuntime: LocalModelRuntimeAdapter) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val modelState by localModelRuntime.state.collectAsState()
    var storedModel by remember(context) { mutableStateOf(LocalModelStore.importedModel(context)) }
    var status by remember {
        mutableStateOf(if (storedModel != null) "A local model is stored on this device." else "No local language model is installed.")
    }
    var importing by remember { mutableStateOf(false) }
    var importProgress by remember { mutableStateOf("") }
    var availableStorageBytes by remember(context) {
        mutableStateOf(LocalModelStore.availableStorageBytes(context))
    }
    var importJob by remember { mutableStateOf<Job?>(null) }
    var modelLoadJob by remember { mutableStateOf<Job?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && importJob?.isActive != true) {
            importJob = scope.launch {
                importing = true
                status = "Importing the selected model into private app storage…"
                importProgress = "Starting model import…"
                try {
                    storedModel = LocalModelStore.importModel(context, uri) { copiedBytes, totalBytes ->
                        withContext(Dispatchers.Main.immediate) {
                            val copiedMb = copiedBytes / (1024L * 1024L)
                            availableStorageBytes = LocalModelStore.availableStorageBytes(context)
                            importProgress = if (totalBytes != null && totalBytes > 0L) {
                                val totalMb = totalBytes / (1024L * 1024L)
                                val percent = (copiedBytes * 100L / totalBytes).coerceIn(0L, 100L)
                                "Copied $copiedMb MB of $totalMb MB ($percent%)"
                            } else {
                                "Copied $copiedMb MB"
                            }
                        }
                    }
                    importProgress = ""
                    status = "Model imported. Load it when you are ready."
                } catch (cancelled: CancellationException) {
                    storedModel = runCatching { LocalModelStore.importedModel(context) }.getOrNull()
                    importProgress = ""
                    status = if (storedModel != null) {
                        "Import cancelled. A complete stored model remains available."
                    } else {
                        "Import cancelled. No complete model is currently stored."
                    }
                    throw cancelled
                } catch (memoryError: OutOfMemoryError) {
                    storedModel = runCatching { LocalModelStore.importedModel(context) }.getOrNull()
                    importProgress = ""
                    status = "The device ran out of memory during model import. The staged file was discarded; free memory and try again."
                } catch (error: Exception) {
                    storedModel = runCatching { LocalModelStore.importedModel(context) }.getOrNull()
                    importProgress = ""
                    status = error.message ?: "Model import failed."
                } finally {
                    availableStorageBytes = LocalModelStore.availableStorageBytes(context)
                    importing = false
                    importJob = null
                }
            }
        }
    }

    ElevatedCard {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("On-device language model", style = MaterialTheme.typography.titleMedium)
            Text(
                "Choose a .litertlm file already on your device. PhoenixOS does not download models or send conversation data anywhere. To switch models, unload the current model, import its replacement, then load the replacement.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            storedModel?.let { file ->
                val info = LocalModelProviderRegistry.inspect(file)
                Text("Stored model · ${file.length() / (1024L * 1024L)} MB", style = MaterialTheme.typography.labelMedium)
                Text(
                    info.explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (info.compatible) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                )
            } ?: Text("No model file stored.", style = MaterialTheme.typography.bodyMedium)

            availableStorageBytes?.let { bytes ->
                val freeMb = bytes / (1024L * 1024L)
                val freeText = if (freeMb >= 1024L) "${freeMb / 1024L} GB" else "${freeMb} MB"
                val canImportMinimumModel = LocalModelStore.canImportAtAvailableStorage(bytes)
                Text(
                    if (canImportMinimumModel) {
                        "Free storage: $freeText · PhoenixOS keeps at least 64 MB available during import."
                    } else {
                        "Low storage: $freeText free. Free more space before importing a model."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (canImportMinimumModel) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.error
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { picker.launch(arrayOf("*/*")) },
                    enabled = !importing && !modelState.loading && !modelState.ready,
                    modifier = Modifier.weight(1f)
                ) { Text(if (storedModel == null) "Import model" else "Switch model") }
                OutlinedButton(
                    onClick = {
                        if (LocalModelStore.removeImportedModel(context)) {
                            storedModel = null
                            availableStorageBytes = LocalModelStore.availableStorageBytes(context)
                            status = "Stored model and temporary import files removed."
                        } else {
                            status = "Could not remove every stored model file."
                        }
                    },
                    enabled = storedModel != null && !modelState.ready && !modelState.loading && !importing,
                    modifier = Modifier.weight(1f)
                ) { Text("Remove") }
            }

            if (importing) {
                Text(importProgress.ifBlank { "Importing model…" }, style = MaterialTheme.typography.labelSmall)
                TextButton(
                    onClick = {
                        status = "Cancelling model import…"
                        importJob?.cancel()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Cancel model import") }
            }

            if (storedModel != null) {
                val info = LocalModelProviderRegistry.inspect(storedModel!!)
                Button(
                    onClick = {
                        if (modelLoadJob?.isActive != true) {
                            modelLoadJob = scope.launch {
                                status = "Loading model with CPU inference…"
                                try {
                                    localModelRuntime.load(storedModel!!)
                                    status = localModelRuntime.state.value.error
                                        ?: if (localModelRuntime.state.value.ready) "Model is loaded and ready." else "Model could not be loaded."
                                } catch (cancelled: CancellationException) {
                                    status = "Model loading cancelled. You can try again when ready."
                                    throw cancelled
                                } catch (error: Exception) {
                                    status = error.message ?: "Model could not be loaded."
                                } finally {
                                    modelLoadJob = null
                                }
                            }
                        }
                    },
                    enabled = info.compatible && !modelState.loading && !modelState.ready && !importing && modelLoadJob?.isActive != true,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (modelState.loading) "Loading…" else if (modelState.ready) "Model ready" else "Load model") }
            }
            if (modelState.loading || modelLoadJob?.isActive == true) {
                TextButton(
                    onClick = {
                        status = "Cancelling model load…"
                        modelLoadJob?.cancel()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Cancel model load") }
            }
            if (modelState.ready) {
                Text("Active model: ${modelState.modelName ?: "Local model"}", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            localModelRuntime.unload()
                            status = "Model unloaded and memory released. You can now switch or remove it."
                        }
                    },
                    enabled = !modelState.generating && !modelState.loading,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Unload model to switch or remove") }
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            modelState.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun LocalAiSetupStepRow(
    title: String,
    detail: String,
    complete: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            if (complete) "✓" else "○",
            style = MaterialTheme.typography.titleMedium,
            color = if (complete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = onClick, enabled = !complete) {
            Text(if (complete) "Ready" else actionLabel)
        }
    }
}

@Composable
private fun WorkspaceTile(
    icon: String,
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 124.dp).animateContentSize(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.82f)
                ) {
                    Text(
                        icon,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Spacer(Modifier.weight(1f))
                Text("↗", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
