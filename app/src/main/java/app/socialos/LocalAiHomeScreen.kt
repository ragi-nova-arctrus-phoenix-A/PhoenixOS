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
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import app.socialos.data.ArchivedConversation
import app.socialos.data.ContactIdentity
import app.socialos.data.LocalAiChatTurn
import app.socialos.data.PersonInsightPromptContext
import app.socialos.data.SocialMessage
import app.socialos.intelligence.LocalContextBundle
import app.socialos.intelligence.LocalContextEngine
import app.socialos.intelligence.LocalMemoryEngine
import app.socialos.intelligence.ContextPreviewWindow
import app.socialos.intelligence.ContextMessageDirection
import app.socialos.intelligence.ConversationMemoryIndexer
import app.socialos.intelligence.MediaContextExcerpt
import app.socialos.intelligence.LocalModelPromptBuilder
import app.socialos.intelligence.ReplyLanguagePreference
import app.socialos.intelligence.PersonContextPreference
import app.socialos.intelligence.ReplyLanguagePreferenceCodec
import app.socialos.intelligence.LocalModelRuntimeAdapter
import app.socialos.intelligence.CommunicationStyleProfile
import app.socialos.intelligence.LocalModelProviderRegistry
import app.socialos.intelligence.LocalModelStore
import app.socialos.intelligence.PersonModelInsightAnalysisQueue
import app.socialos.intelligence.ConversationMemoryWorkQueue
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

private fun isLocalModelContextLimitError(message: String?): Boolean {
    val value = message.orEmpty().lowercase()
    return listOf("token", "context window", "context length", "sequence length", "prompt too long", "input too long")
        .any { value.contains(it) }
}

private data class LocalAiChatMessage(val isUser: Boolean, val text: String)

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
    var contextBundle by remember { mutableStateOf<LocalContextBundle?>(LocalContextBundle(emptyList(), 0, 0, emptyList(), 0)) }
    var showAllContextMessages by rememberSaveable { mutableStateOf(false) }
    var contextMessageQuery by rememberSaveable { mutableStateOf("") }
    var contextMessageDirection by rememberSaveable { mutableStateOf(ContextMessageDirection.ALL) }
    var contextStatus by remember { mutableStateOf("Choose a conversation only if you want to focus on one. Otherwise, PhoenixOS uses your available chats automatically.") }
    var preparing by remember { mutableStateOf(false) }
    val contextPreparationGuard = remember { LatestOperationGuard() }
    var contextPreparationJob by remember { mutableStateOf<Job?>(null) }
    var indexingProgress by remember { mutableStateOf("") }
    var replyContextRevision by remember { mutableStateOf(0) }
    var chatMessages by remember { mutableStateOf<List<LocalAiChatMessage>>(emptyList()) }
    val chatScrollState = rememberScrollState()
    var chatInput by rememberSaveable { mutableStateOf("") }
    var chatContextRevision by remember { mutableIntStateOf(-1) }
    var chatSending by remember { mutableStateOf(false) }
    var chatGenerationJob by remember { mutableStateOf<Job?>(null) }
    var loadedChatSessionId by remember { mutableStateOf<String?>(null) }
    var autoBriefedSessionId by remember { mutableStateOf<String?>(null) }
    var showSourceDetails by rememberSaveable { mutableStateOf(false) }
    var contextControlsExpanded by rememberSaveable { mutableStateOf(false) }
    var personContextGeneration by remember { mutableIntStateOf(0) }

    // The user should not have to press Load every time they open PhoenixOS.
    // Reuse an already imported model on the chat-first home, subject to the
    // runtime's existing memory and compatibility gates. Never download one.
    LaunchedEffect(Unit) {
        if (!localModelRuntime.state.value.ready && !localModelRuntime.state.value.loading) {
            val savedModel = withContext(Dispatchers.IO) {
                LocalModelStore.importedModels(context).firstOrNull()
            }
            if (savedModel != null && !localModelRuntime.state.value.ready && !localModelRuntime.state.value.loading) {
                try {
                    localModelRuntime.load(savedModel)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // The runtime exposes a safe, user-visible load error in its state.
                }
            }
        }
    }

    // Archive indexing and deterministic People analysis continue without a model.
    // Semantic extraction uses the same local engine only while chat is idle.
    LaunchedEffect(localModelState.ready, chatSending, preparing, workspaceLoading) {
        if (chatSending || preparing || workspaceLoading) return@LaunchedEffect
        delay(30_000L)
        while (
            !chatSending &&
            !preparing &&
            !workspaceLoading &&
            !localModelRuntime.state.value.generating
        ) {
            try {
                withContext(Dispatchers.IO) {
                    ConversationMemoryWorkQueue.reconcileAndDrain(context.applicationContext)
                    if (localModelRuntime.state.value.ready) {
                        PersonModelInsightAnalysisQueue.reconcile(context.applicationContext)
                        PersonModelInsightAnalysisQueue.drain(context.applicationContext, localModelRuntime)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Durable work remains queued for the next idle pass.
            }
            delay(60_000L)
        }
    }
    val chatSessionId = selectedContact?.let { "person:${it.contactId}" }
        ?: selectedConversation?.let { "conversation:${it.conversationKey}" }
        ?: "all-conversations"
    val chatScopeType = when {
        selectedContact != null -> "person"
        selectedConversation != null -> "conversation"
        else -> "all"
    }
    val chatScopeLabel = selectedContact?.displayName
        ?: selectedConversation?.displayLabel
        ?: "All imported conversations"


    // Keep the newest user/assistant turn visible as the conversation grows.
    LaunchedEffect(chatMessages.size, chatSending, localModelState.generating) {
        chatScrollState.animateScrollTo(chatScrollState.maxValue)
    }

    fun invalidateReplyContext() {
        replyContextRevision += 1
        chatContextRevision = -1
        chatInput = ""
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
        contextBundle = LocalContextBundle(emptyList(), 0, 0, emptyList(), 0)
        contextStatus = "Choose a conversation only if you want to focus on one. Otherwise, PhoenixOS uses your available chats automatically."
        focus = ""
    }

    fun selectReplyLanguage(preference: ReplyLanguagePreference) {
        if (replyLanguage != preference) {
            replyLanguage = preference
            languagePreferences.edit()
                .putString(ReplyLanguagePreferenceCodec.STORAGE_KEY, ReplyLanguagePreferenceCodec.encode(preference))
                .apply()
            invalidateReplyContext()
        }
        replyLanguageMenuOpen = false
    }


    LaunchedEffect(chatSessionId, chatScopeType, chatScopeLabel) {
        chatGenerationJob?.cancel()
        chatGenerationJob = null
        chatSending = false
        loadedChatSessionId = null
        chatMessages = emptyList()
        chatContextRevision = -1
        runCatching { localModelRuntime.resetConversation() }
        try {
            val restored = DatabaseAccess.scope.withAccess {
                val archive = LocalDatabase.get(context).archiveDao()
                archive.touchLocalAiChatSession(chatSessionId, chatScopeType, chatScopeLabel, System.currentTimeMillis())
                archive.localAiChatTurns(chatSessionId)
            }
            chatMessages = restored.map { LocalAiChatMessage(it.isUser, it.content) }
            loadedChatSessionId = chatSessionId
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadedChatSessionId = chatSessionId
        }
    }


    LaunchedEffect(chatSessionId, contextBundle, localModelState.ready, loadedChatSessionId, preparing) {
        val person = selectedContact ?: return@LaunchedEffect
        val bundle = contextBundle ?: return@LaunchedEffect
        if (!localModelState.ready || preparing || loadedChatSessionId != chatSessionId ||
            bundle.messages.isEmpty() || chatMessages.isNotEmpty() || chatSending ||
            autoBriefedSessionId == chatSessionId
        ) return@LaunchedEffect
        chatSending = true
        chatGenerationJob = scope.launch {
            try {
                localModelRuntime.resetConversation()
                val relationshipHistory = DatabaseAccess.scope.withAccess {
                    val db = LocalDatabase.get(context)
                    val linkedKeys = db.archiveDao().linkedParticipants()
                        .filter { it.contactId == person.contactId }
                        .map { it.conversationKey }
                    LocalMemoryEngine.retrieveRelevantMessages(
                        archiveDao = db.archiveDao(),
                        messageDao = db.messageDao(),
                        conversationKeys = (bundle.messages.map { it.conversationKey } + linkedKeys).distinct(),
                        query = "plans promises commitments decisions dates reminders preferences milestones",
                        maxMessages = 24
                    )
                }
                val briefingContext = LocalContextEngine.build(
                    bundle.messages + relationshipHistory,
                    "important plans, shared topics, communication preferences and recent changes",
                    maxMessages = 32,
                    maxCharacters = 8_000
                )
                val briefingMedia = if (relationshipHistory.isEmpty()) bundle.mediaContext else {
                    val mediaRows = DatabaseAccess.scope.withAccess {
                        LocalDatabase.get(context).archiveDao().mediaContextForMessages(relationshipHistory.map { it.id })
                    }
                    (bundle.mediaContext + mediaRows.map {
                        MediaContextExcerpt(it.senderLabel, it.mimeType, it.category, it.description, it.transcript)
                    }).distinctBy { listOf(it.senderLabel, it.mimeType, it.category, it.description, it.transcript).joinToString("|") }.take(6)
                }
                localModelRuntime.generate(
                    LocalModelPromptBuilder.buildAssistantContextPrompt(
                        messages = briefingContext.messages,
                        userMessage = "Give me a short, kind, practical overview of my conversations with ${person.displayName}. Organise what we usually talk about, any clearly evidenced plans or promises that may need follow-up, and any explicit communication preferences. Separate confirmed facts from uncertain possibilities. Do not guess their feelings or intentions. End with at most two useful next steps, and say when there is not enough evidence.",
                        focus = "people relationship overview and useful follow-ups",
                        mediaContext = briefingMedia,
                        personInsights = bundle.personInsights,
                        styleProfile = styleProfile,
                        replyLanguage = replyLanguage
                    )
                )
                val answer = localModelRuntime.state.value.response.trim()
                if (answer.isNotBlank()) {
                    chatMessages = listOf(LocalAiChatMessage(isUser = false, text = answer))
                    DatabaseAccess.scope.withAccess {
                        val archive = LocalDatabase.get(context).archiveDao()
                        archive.touchLocalAiChatSession(chatSessionId, chatScopeType, chatScopeLabel, System.currentTimeMillis())
                        archive.insertLocalAiChatTurn(
                            LocalAiChatTurn(sessionId = chatSessionId, turnIndex = 0, isUser = false, content = answer.take(8_000), createdAt = System.currentTimeMillis())
                        )
                        archive.pruneLocalAiChatTurns(chatSessionId)
                        autoBriefedSessionId = chatSessionId
                    }
                    chatContextRevision = replyContextRevision
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                chatMessages = listOf(LocalAiChatMessage(isUser = false, text = "I have your linked conversations ready, but couldn't prepare the overview: ${error.message ?: "local analysis failed"}. You can still ask me anything."))
            } finally {
                chatSending = false
            }
        }
    }

    LaunchedEffect(chatSessionId, contextBundle, localModelState.ready, loadedChatSessionId, preparing) {
        if (selectedContact != null || !localModelState.ready || preparing ||
            loadedChatSessionId != chatSessionId || chatMessages.isNotEmpty() || chatSending ||
            autoBriefedSessionId == chatSessionId || conversations.isEmpty()
        ) return@LaunchedEffect
        val bundle = contextBundle ?: return@LaunchedEffect
        if (bundle.messages.isEmpty()) return@LaunchedEffect
        chatSending = true
        chatGenerationJob = scope.launch {
            try {
                val keys = conversations.map { it.conversationKey }.distinct()
                val history = DatabaseAccess.scope.withAccess {
                    val db = LocalDatabase.get(context)
                    LocalMemoryEngine.retrieveRelevantMessages(
                        archiveDao = db.archiveDao(),
                        messageDao = db.messageDao(),
                        conversationKeys = keys,
                        query = "recurring topics important plans promises decisions dates reminders preferences milestones and recent changes",
                        maxMessages = 24
                    )
                }
                val analysisContext = LocalContextEngine.build(
                    bundle.messages + history,
                    "recurring topics, important plans, decisions, commitments, preferences and recent changes across all imported conversations",
                    maxMessages = 20,
                    maxCharacters = 5_200
                )
                localModelRuntime.resetConversation()
                localModelRuntime.generate(
                    LocalModelPromptBuilder.buildAssistantContextPrompt(
                        messages = analysisContext.messages,
                        userMessage = "Analyse my imported conversations across all available chats. Give me a useful overview of the recurring topics, important plans or promises, recent changes, and anything I may need to follow up on. Attribute details to the relevant person or chat when possible. Separate direct evidence from uncertain patterns. Do not guess anyone's feelings or intentions. Be specific rather than giving generic advice.",
                        focus = "overall conversation analysis and practical follow-ups",
                        personInsights = bundle.personInsights,
                        styleProfile = styleProfile,
                        replyLanguage = replyLanguage
                    )
                )
                val answer = localModelRuntime.state.value.response.trim()
                if (answer.isNotBlank()) {
                    chatMessages = listOf(LocalAiChatMessage(isUser = false, text = answer))
                    DatabaseAccess.scope.withAccess {
                        val archive = LocalDatabase.get(context).archiveDao()
                        archive.touchLocalAiChatSession(chatSessionId, chatScopeType, chatScopeLabel, System.currentTimeMillis())
                        archive.insertLocalAiChatTurn(
                            LocalAiChatTurn(sessionId = chatSessionId, turnIndex = 0, isUser = false, content = answer.take(8_000), createdAt = System.currentTimeMillis())
                        )
                        archive.pruneLocalAiChatTurns(chatSessionId)
                        autoBriefedSessionId = chatSessionId
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                chatMessages = listOf(LocalAiChatMessage(isUser = false, text = "I couldn't finish the first archive analysis: ${error.message ?: "local analysis failed"}. You can still ask a question below."))
            } finally {
                chatSending = false
            }
        }
    }

    // Load the chat workspace independently of model readiness. Full-history indexing
    // and People analysis are owned by the durable background queues in MainActivity.
    LaunchedEffect(workspaceLoadAttempt) {
        workspaceLoading = conversations.isEmpty() && contacts.isEmpty()
        preparing = true
        workspaceLoadError = null
        contextBundle = LocalContextBundle(emptyList(), 0, 0, emptyList(), 0)
        try {
            val loaded = DatabaseAccess.scope.withAccess {
                val db = LocalDatabase.get(context)
                Triple(
                    db.archiveDao().conversations(),
                    db.archiveDao().contacts(),
                    db.archiveDao().linkedParticipants()
                )
            }
            conversations = loaded.first
            contacts = loaded.second
            workspaceLoading = false
            if (loaded.first.isEmpty()) {
                contextStatus = "No imported conversations yet. Import a chat to build local context."
                return@LaunchedEffect
            }
            contextStatus = "Preparing relevant conversation context…"
            val preparedContext = withContext(Dispatchers.IO) {
                val allConversationKeys = loaded.first.map { it.conversationKey }.distinct()
                val recent = DatabaseAccess.scope.withAccess {
                    val messageDao = LocalDatabase.get(context).messageDao()
                    val recentMessages = mutableListOf<SocialMessage>()
                    var nonEmptyChats = 0
                    for (key in allConversationKeys) {
                        if (nonEmptyChats >= 8) break
                        val rows = messageDao.contextMessages(key, 16)
                        if (rows.isNotEmpty()) {
                            recentMessages.addAll(rows)
                            nonEmptyChats += 1
                        }
                    }
                    recentMessages
                }
                val retrievalFocus = recent.firstOrNull { !it.isOutgoing }?.body
                    ?: recent.firstOrNull()?.body.orEmpty()
                val historical = DatabaseAccess.scope.withAccess {
                    val db = LocalDatabase.get(context)
                    LocalMemoryEngine.retrieveRelevantMessages(
                        archiveDao = db.archiveDao(),
                        messageDao = db.messageDao(),
                        conversationKeys = allConversationKeys,
                        query = "recurring topics important plans promises decisions dates reminders preferences milestones and recent changes",
                        maxMessages = 24
                    )
                }
                val prepared = withContext(Dispatchers.Default) {
                    LocalContextEngine.build(
                        recent + historical,
                        retrievalFocus,
                        maxMessages = 32,
                        maxCharacters = 8_000
                    )
                }
                val linkedPeople = loaded.third.distinctBy { it.contactId }
                val personMemory = if (linkedPeople.isEmpty()) emptyList() else DatabaseAccess.scope.withAccess {
                    val archive = LocalDatabase.get(context).archiveDao()
                    linkedPeople.flatMap { person ->
                        archive.promptInsightsForContact(person.contactId).map { insight ->
                            LocalMemoryEngine.promptContextLine(person.contactName, insight)
                        }
                    }.filter { it.statement.isNotBlank() }.distinctBy { it.category + it.statement }.take(12)
                }
                val media = if (prepared.messages.isEmpty()) emptyList() else DatabaseAccess.scope.withAccess {
                    LocalDatabase.get(context).archiveDao().mediaContextForMessages(prepared.messages.map { it.id })
                }
                prepared.copy(
                    mediaContext = media.distinctBy { it.attachmentId }.take(6).map {
                        MediaContextExcerpt(it.senderLabel, it.mimeType, it.category, it.description, it.transcript)
                    },
                    personInsights = personMemory
                )
            }
            contextBundle = preparedContext
            contextStatus = if (preparedContext.messages.isEmpty()) {
                "No usable messages were found in the imported archive yet. Background indexing will continue separately."
            } else {
                "Archive ready · ${loaded.first.size} chats · ${preparedContext.messages.size} relevant/recent messages prepared. Full-history indexing continues in the background."
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            workspaceLoadError = error.message?.takeIf { it.isNotBlank() }
                ?: "PhoenixOS could not load your saved workspace."
        } finally {
            workspaceLoading = false
            preparing = false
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
            contextBundle = LocalContextBundle(emptyList(), 0, 0, emptyList(), 0)
            contextStatus = "Getting this person’s conversations ready…"
            onInitialContactConsumed()
        }
    }
    LaunchedEffect(selectedContact?.contactId, personContextGeneration) {
        val person = selectedContact ?: return@LaunchedEffect
        contextPreparationJob?.cancel()
        val operationToken = contextPreparationGuard.begin()
        contextPreparationJob = scope.launch {
            preparing = true
            contextBundle = LocalContextBundle(emptyList(), 0, 0, emptyList(), 0)
            contextStatus = "Getting ${person.displayName}'s conversations ready…"
            indexingProgress = "Loading this person’s conversations…"
            try {
                val sourceData = DatabaseAccess.scope.withAccess {
                    val db = LocalDatabase.get(context)
                    db.archiveDao().linkedParticipants().filter { it.contactId == person.contactId } to
                        db.messageDao().contextMessagesForContact(person.contactId, 120)
                }
                if (!contextPreparationGuard.isCurrent(operationToken)) return@launch
                val links = sourceData.first
                val recent = sourceData.second
                if (links.isEmpty() || recent.isEmpty()) {
                    contextStatus = "I have not found enough evidence to match messages to this person yet. I will keep checking as you add chats and ask if I need your help."
                    return@launch
                }
                val keys = links.map { it.conversationKey }.distinct()
                indexingProgress = "Retrieving older matching messages from the saved archive index…"
                val retrievalFocus = focus.ifBlank { recent.firstOrNull { !it.isOutgoing }?.body.orEmpty() }
                val terms = ConversationMemoryIndexer.expandQueryTerms(retrievalFocus).take(24)
                val signals = ConversationMemoryIndexer.signalTypesForQuery(retrievalFocus)
                val historical = DatabaseAccess.scope.withAccess {
                    val db = LocalDatabase.get(context)
                    val archive = db.archiveDao()
                    val ids = keys.flatMap { key ->
                        (if (terms.isEmpty()) emptyList() else archive.conversationMemoryEvidenceForTerms(key, terms, 16).map { it.messageId }) +
                            (if (signals.isEmpty()) emptyList() else archive.conversationMemorySignalsForTypes(key, signals, 12).map { it.messageId })
                    }.distinct()
                    val allowed = links.map { it.conversationKey to it.senderLabel }.toSet()
                    if (ids.isEmpty()) emptyList() else db.messageDao().messagesByIds(ids).filter {
                        it.isOutgoing || (it.conversationKey to it.sender) in allowed
                    }
                }
                if (!contextPreparationGuard.isCurrent(operationToken)) return@launch
                val selected = withContext(Dispatchers.Default) {
                    LocalContextEngine.build(recent + historical, retrievalFocus, maxMessages = 32, maxCharacters = 8_000)
                }
                val preferences = context.getSharedPreferences("phoenixos_ai", Context.MODE_PRIVATE)
                val includePeopleMemory = PersonContextPreference.decode(
                    if (preferences.contains(PersonContextPreference.STORAGE_KEY)) preferences.getBoolean(PersonContextPreference.STORAGE_KEY, true) else null
                )
                val personInsights = if (!includePeopleMemory) emptyList() else DatabaseAccess.scope.withAccess {
                    val archive = LocalDatabase.get(context).archiveDao()
                    val savedMemories = archive.promptInsightsForContact(person.contactId)
                    val peopleById = archive.contacts().associateBy { it.contactId }
                    val confirmedConnections = archive.relationshipLinks().mapNotNull { link ->
                        val otherId = when (person.contactId) {
                            link.personAId -> link.personBId
                            link.personBId -> link.personAId
                            else -> return@mapNotNull null
                        }
                        val otherPerson = peopleById[otherId] ?: return@mapNotNull null
                        PersonInsightPromptContext(
                            category = "User-confirmed relationship link",
                            statement = "${person.displayName} is linked to ${otherPerson.displayName} as ${link.relationshipLabel}." +
                                link.note.takeIf { it.isNotBlank() }?.let { " User's note: ${it.take(180)}" }.orEmpty(),
                            confidence = 1f,
                            origin = "user_confirmed"
                        )
                    }
                    savedMemories + confirmedConnections.take(12)
                }
                val media = if (selected.messages.isEmpty()) emptyList() else DatabaseAccess.scope.withAccess {
                    LocalDatabase.get(context).archiveDao().mediaContextForMessages(selected.messages.map { it.id })
                }
                if (!contextPreparationGuard.isCurrent(operationToken)) return@launch
                contextBundle = selected.copy(
                    mediaContext = media.distinctBy { it.attachmentId }.take(6).map {
                        MediaContextExcerpt(it.senderLabel, it.mimeType, it.category, it.description, it.transcript)
                    },
                    personInsights = personInsights
                )
                contextStatus = "Ready · ${selected.messages.size} messages from ${keys.size} chats and ${personInsights.size} saved details about this person."
                showSourceDetails = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (contextPreparationGuard.isCurrent(operationToken)) {
                    contextBundle = LocalContextBundle(emptyList(), 0, 0, emptyList(), 0)
                    contextStatus = "I couldn't prepare this person's conversations just now. Please try again."
                }
            } finally {
                if (contextPreparationGuard.isCurrent(operationToken)) {
                    preparing = false
                    contextPreparationJob = null
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Keep the landing screen chat-first; legacy setup hero content stays hidden.
        

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Legacy manual context selectors are hidden; the chat panel below remains visible.
                
                    Text("PhoenixOS", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("Ask about your conversations, people, plans or anything you want to understand.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (workspaceLoading || preparing || loadedChatSessionId != chatSessionId) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                when {
                                    workspaceLoading -> "Opening your workspace…"
                                    preparing -> "Preparing your conversations and People memories…"
                                    else -> "Restoring your conversation…"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Column(Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 360.dp).verticalScroll(chatScrollState), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (chatMessages.isEmpty()) {
                            Text(if (localModelState.ready) "What would you like to understand?" else "Add the AI file supplied with PhoenixOS to start chatting.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        chatMessages.forEach { message ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start) {
                                Surface(color = if (message.isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(18.dp), modifier = Modifier.widthIn(max = 320.dp)) {
                                    Text(message.text, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = if (message.isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (localModelState.generating || chatSending) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(18.dp)) {
                                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                                        Text(localModelState.response.ifBlank { "Thinking on your device…" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    OutlinedTextField(value = chatInput, onValueChange = { chatInput = it.take(2_000) }, modifier = Modifier.fillMaxWidth(), label = { Text("Message PhoenixOS") }, placeholder = { Text("Ask anything…") }, minLines = 1, maxLines = 3, enabled = localModelState.ready && !localModelState.generating && !chatSending && !workspaceLoading && !preparing && loadedChatSessionId == chatSessionId)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            chatGenerationJob?.cancel()
                            chatGenerationJob = null
                            chatMessages = emptyList()
                            chatContextRevision = -1
                            chatInput = ""
                            scope.launch {
                                DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao().clearLocalAiChatTurns(chatSessionId)
                                }
                                localModelRuntime.resetConversation()
                            }
                        }, enabled = chatMessages.isNotEmpty() && !localModelState.generating && !chatSending) { Text("New chat") }
                        if (localModelState.generating || chatSending) {
                            TextButton(
                                onClick = { chatGenerationJob?.cancel() },
                                enabled = chatGenerationJob?.isActive == true
                            ) { Text("Stop") }
                        }
                        Spacer(Modifier.weight(1f))
                        Button(onClick = {
                            val bundle = contextBundle ?: LocalContextBundle(emptyList(), 0, 0, emptyList(), 0)
                            val question = chatInput.trim().take(2_000)
                            if (question.isNotBlank() && localModelState.ready && !chatSending && !localModelState.generating) {
                                val sessionIdForTurn = chatSessionId
                                val priorChatTurns = chatMessages.takeLast(6).map { it.isUser to it.text }
                                chatInput = ""
                                chatMessages = chatMessages + LocalAiChatMessage(isUser = true, text = question)
                                chatSending = true
                                chatGenerationJob = scope.launch {
                                    try {
                                        DatabaseAccess.scope.withAccess {
                                            val archive = LocalDatabase.get(context).archiveDao()
                                            archive.touchLocalAiChatSession(sessionIdForTurn, chatScopeType, chatScopeLabel, System.currentTimeMillis())
                                            val nextIndex = (archive.lastLocalAiChatTurnIndex(sessionIdForTurn) ?: -1) + 1
                                            archive.insertLocalAiChatTurn(
                                                LocalAiChatTurn(sessionId = sessionIdForTurn, turnIndex = nextIndex, isUser = true, content = question, createdAt = System.currentTimeMillis())
                                            )
                                            archive.pruneLocalAiChatTurns(sessionIdForTurn)
                                        }
                                        val retrievedMessages = DatabaseAccess.scope.withAccess {
                                            val db = LocalDatabase.get(context)
                                            val archive = db.archiveDao()
                                            val participantLinks = archive.linkedParticipants()
                                            val namedPeopleIds = archive.contacts().filter { person ->
                                                val name = person.displayName.trim()
                                                name.length >= 3 && question.contains(name, ignoreCase = true)
                                            }.map { it.contactId }.toSet()
                                            val selectedKeys = if (selectedContact != null) {
                                                bundle.messages.map { it.conversationKey } +
                                                    participantLinks.filter { it.contactId == selectedContact?.contactId }
                                                        .map { it.conversationKey }
                                            } else {
                                                listOfNotNull(selectedConversation?.conversationKey) +
                                                    conversations.map { it.conversationKey }
                                            }
                                            // A named second person must contribute their own linked
                                            // conversations even when the chat is currently scoped to
                                            // someone else; otherwise cross-person comparisons are
                                            // missing the very evidence they ask the model to compare.
                                            val namedPeopleKeys = namedPeopleIds.flatMap { contactId ->
                                                participantLinks.filter { it.contactId == contactId }
                                                    .take(2).map { it.conversationKey }
                                            }
                                            // Reserve up to two conversations per named person before
                                            // filling remaining retrieval slots from the current scope.
                                            val conversationKeys = (namedPeopleKeys + selectedKeys).distinct()
                                            LocalMemoryEngine.retrieveRelevantMessages(
                                                archiveDao = archive,
                                                messageDao = db.messageDao(),
                                                conversationKeys = conversationKeys,
                                                query = question,
                                                maxMessages = 24
                                            )
                                        }
                                        // Pull profile memories for every explicitly named person, plus
                                        // people represented in the retrieved conversations. This lets
                                        // one question compare two or more people instead of silently
                                        // using only the currently selected person's profile.
                                        val queryPeopleInsights = DatabaseAccess.scope.withAccess {
                                            val db = LocalDatabase.get(context)
                                            val archive = db.archiveDao()
                                            val allPeople = archive.contacts()
                                            val participantLinks = archive.linkedParticipants()
                                            val relevantKeys = (bundle.messages + retrievedMessages)
                                                .map { it.conversationKey }.toSet()
                                            val mentionedIds = allPeople.filter { person ->
                                                val name = person.displayName.trim()
                                                name.length >= 3 && question.contains(name, ignoreCase = true)
                                            }.map { it.contactId }
                                            val inContextIds = participantLinks
                                                .filter { it.conversationKey in relevantKeys }
                                                .map { it.contactId }
                                            val selectedIds = listOfNotNull(selectedContact?.contactId)
                                            val chosenIds = (mentionedIds + selectedIds + inContextIds)
                                                .distinct().take(4)
                                            val peopleById = allPeople.associateBy { it.contactId }
                                            val confirmedLinks = archive.relationshipLinks()
                                                .filter { it.personAId in chosenIds && it.personBId in chosenIds }
                                                .take(2)
                                                .mapNotNull { link ->
                                                    val first = peopleById[link.personAId] ?: return@mapNotNull null
                                                    val second = peopleById[link.personBId] ?: return@mapNotNull null
                                                    PersonInsightPromptContext(
                                                        category = "Confirmed relationship",
                                                        statement = "${first.displayName} is linked to ${second.displayName} as ${link.relationshipLabel}" +
                                                            link.note.takeIf { it.isNotBlank() }?.let { ". User note: ${it.take(100)}" }.orEmpty(),
                                                        confidence = 1f,
                                                        origin = "user_confirmed"
                                                    )
                                                }
                                            val perPersonMemories = chosenIds.mapNotNull { id ->
                                                val person = peopleById[id] ?: return@mapNotNull null
                                                archive.promptInsightsForContact(id).firstOrNull()?.let { insight ->
                                                    insight.copy(category = "${person.displayName} · ${insight.category}")
                                                }
                                            }
                                            (confirmedLinks + perPersonMemories + bundle.personInsights)
                                                .distinctBy { it.category + it.statement }
                                                .take(4)
                                        }
                                        val retrievedMedia = if (retrievedMessages.isEmpty()) emptyList() else DatabaseAccess.scope.withAccess {
                                            LocalDatabase.get(context).archiveDao().mediaContextForMessages(retrievedMessages.map { it.id })
                                                .distinctBy { it.attachmentId }.take(2).map {
                                                    MediaContextExcerpt(it.senderLabel, it.mimeType, it.category, it.description, it.transcript)
                                                }
                                        }
                                        val queryMedia = (bundle.mediaContext + retrievedMedia).distinctBy {
                                            listOf(it.senderLabel, it.mimeType, it.category, it.description, it.transcript).joinToString("|")
                                        }.take(1)
                                        val queryContext = LocalContextEngine.build(
                                            bundle.messages + retrievedMessages,
                                            question,
                                            maxMessages = 20,
                                            maxCharacters = 5_200
                                        )
                                        // Start each turn with a fresh active local-runtime conversation. The last
                                        // six visible turns are rehydrated above, so native KV-cache
                                        // growth cannot exhaust the small model's context window.
                                        localModelRuntime.resetConversation()
                                        chatContextRevision = replyContextRevision
                                        localModelRuntime.generate(LocalModelPromptBuilder.buildAssistantContextPrompt(
                                            messages = queryContext.messages,
                                            userMessage = question,
                                            focus = question,
                                            mediaContext = queryMedia,
                                            personInsights = queryPeopleInsights,
                                            styleProfile = styleProfile,
                                            replyLanguage = replyLanguage,
                                            priorChatTurns = priorChatTurns
                                        ))
                                        var generationState = localModelRuntime.state.value
                                        if (isLocalModelContextLimitError(generationState.error)) {
                                            // One automatic compact retry handles token/context limits
                                            // reported by the active local runtime without asking the user to reset chat.
                                            localModelRuntime.resetConversation()
                                            localModelRuntime.generate(LocalModelPromptBuilder.buildAssistantFollowUpPrompt(
                                                userMessage = question,
                                                relevantMessages = retrievedMessages.takeLast(3),
                                                personInsights = queryPeopleInsights.take(2),
                                                priorChatTurns = priorChatTurns.takeLast(2)
                                            ))
                                            generationState = localModelRuntime.state.value
                                        }
                                        val answer = generationState.response.trim()
                                        if (answer.isBlank() && generationState.error != null) {
                                            val friendlyError = if (isLocalModelContextLimitError(generationState.error)) {
                                                "That question needs more context than this small local model can fit at once. Try naming the people or narrowing the question."
                                            } else {
                                                "I couldn't finish that answer. Please try again."
                                            }
                                            chatMessages = chatMessages + LocalAiChatMessage(isUser = false, text = friendlyError)
                                        }
                                        if (answer.isNotBlank()) {
                                            chatMessages = chatMessages + LocalAiChatMessage(isUser = false, text = answer)
                                            DatabaseAccess.scope.withAccess {
                                                val archive = LocalDatabase.get(context).archiveDao()
                                                val nextIndex = (archive.lastLocalAiChatTurnIndex(sessionIdForTurn) ?: -1) + 1
                                                archive.insertLocalAiChatTurn(
                                                    LocalAiChatTurn(sessionId = sessionIdForTurn, turnIndex = nextIndex, isUser = false, content = answer.take(8_000), createdAt = System.currentTimeMillis())
                                                )
                                                archive.pruneLocalAiChatTurns(sessionIdForTurn)
                                            }
                                        }
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (error: Exception) {
                                        chatContextRevision = -1
                                        chatMessages = chatMessages + LocalAiChatMessage(isUser = false, text = "I couldn't complete that response just now. Please try again.")
                                    } finally {
                                        chatSending = false
                                    }
                                }
                            }
                        }, enabled = chatInput.isNotBlank() && localModelState.ready && !localModelState.generating && !chatSending && !workspaceLoading && !preparing && loadedChatSessionId == chatSessionId) { Text("Send") }
                    }
                    localModelState.error?.let { Text("Your AI file could not be prepared. Try the recommended PhoenixOS file or choose a smaller one.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                }
            }

        // Workspace tiles stay in the side menu so the home screen remains a focused AI chat.
        

    }
}


@Composable
internal fun LocalModelSettingsCard(localModelRuntime: LocalModelRuntimeAdapter) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val modelState by localModelRuntime.state.collectAsState()
    var storedModel by remember(context) {
        val savedModels = LocalModelStore.importedModels(context)
        val activeModel = savedModels.firstOrNull { it.name == modelState.modelName }
        mutableStateOf(activeModel ?: savedModels.firstOrNull())
    }
    var selectedFormatId by rememberSaveable {
        mutableStateOf(if (storedModel?.extension.equals("gguf", ignoreCase = true)) "gguf" else "litertlm")
    }
    val selectedFormat = if (selectedFormatId == "gguf") {
        app.socialos.intelligence.LocalModelFormat.GGUF
    } else {
        app.socialos.intelligence.LocalModelFormat.LITERT_LM
    }
    LaunchedEffect(selectedFormatId) {
        storedModel = LocalModelStore.importedModel(context, selectedFormat)
    }
    LaunchedEffect(modelState.ready, modelState.modelName) {
        if (modelState.ready) {
            selectedFormatId = if (modelState.modelName?.endsWith(".gguf", ignoreCase = true) == true) "gguf" else "litertlm"
        }
    }
    var status by remember {
        mutableStateOf(if (storedModel != null) "An AI file is already on this phone." else "Choose the AI file supplied with PhoenixOS.")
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
            val previousModel = storedModel
            importJob = scope.launch {
                importing = true
                status = "Adding your AI file to this phone…"
                importProgress = "Getting everything ready…"
                try {
                    if (localModelRuntime.state.value.ready) localModelRuntime.unload()
                    val imported = LocalModelStore.importModel(context, uri) { copiedBytes, totalBytes ->
                        withContext(Dispatchers.Main.immediate) {
                            availableStorageBytes = LocalModelStore.availableStorageBytes(context)
                            importProgress = if (totalBytes != null && totalBytes > 0L) {
                                val percent = (copiedBytes * 100L / totalBytes).coerceIn(0L, 100L)
                                "Preparing your assistant… $percent%"
                            } else {
                                "Preparing your assistant…"
                            }
                        }
                    }
                    selectedFormatId = if (imported.extension.equals("gguf", ignoreCase = true)) "gguf" else "litertlm"
                    storedModel = imported
                    importProgress = ""
                    status = "Your AI file is ready. Preparing your assistant…"
                    modelLoadJob = scope.launch {
                        try {
                            localModelRuntime.load(imported)
                            status = if (localModelRuntime.state.value.ready) {
                                "Your assistant is ready."
                            } else {
                                "PhoenixOS could not prepare this AI file on this phone. Try the recommended file."
                            }
                        } catch (cancelled: CancellationException) {
                            status = "AI setup was paused. You can try again from Settings."
                            throw cancelled
                        } catch (_: Exception) {
                            status = "PhoenixOS could not prepare this AI file on this phone. Try the recommended file."
                        } finally {
                            modelLoadJob = null
                        }
                    }
                } catch (cancelled: CancellationException) {
                    storedModel = previousModel?.takeIf { it.isFile }
                        ?: runCatching { LocalModelStore.importedModel(context, selectedFormat) }.getOrNull()
                    if (storedModel != null && !localModelRuntime.state.value.ready) {
                        runCatching { localModelRuntime.load(storedModel!!) }
                    }
                    importProgress = ""
                    status = if (storedModel != null) {
                        "Setup was cancelled. Your previous assistant is ready again."
                    } else {
                        "Setup was cancelled. Choose the AI file again whenever you are ready."
                    }
                    throw cancelled
                } catch (memoryError: OutOfMemoryError) {
                    storedModel = previousModel?.takeIf { it.isFile }
                        ?: runCatching { LocalModelStore.importedModel(context, selectedFormat) }.getOrNull()
                    if (storedModel != null && !localModelRuntime.state.value.ready) {
                        runCatching { localModelRuntime.load(storedModel!!) }
                    }
                    importProgress = ""
                    status = "This AI file could not be added safely. Close other apps, free some space and try again."
                } catch (error: Exception) {
                    storedModel = previousModel?.takeIf { it.isFile }
                        ?: runCatching { LocalModelStore.importedModel(context, selectedFormat) }.getOrNull()
                    if (storedModel != null && !localModelRuntime.state.value.ready) {
                        runCatching { localModelRuntime.load(storedModel!!) }
                    }
                    importProgress = ""
                    status = "PhoenixOS could not add that file. Choose the AI file supplied with PhoenixOS and try again."
                } finally {
                    availableStorageBytes = LocalModelStore.availableStorageBytes(context)
                    importing = false
                    importJob = null
                }
            }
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
            Text("PhoenixOS AI", style = MaterialTheme.typography.titleMedium)
            Text(
                "Your assistant runs on this phone. Choose the AI file supplied with PhoenixOS once; PhoenixOS recognises it, checks it and prepares it automatically. Nothing is downloaded in the background.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            storedModel?.let { file ->
                val info = LocalModelProviderRegistry.inspect(file)
                Text("AI file found on this phone", style = MaterialTheme.typography.labelMedium)
                Text(
                    if (info.compatible) "This file is ready to use." else "This file cannot be used by PhoenixOS. Choose a compatible AI file instead.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (info.compatible) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                )
            } ?: Text("No AI file has been added yet. Choose the file supplied with PhoenixOS and we will take care of the rest.", style = MaterialTheme.typography.bodyMedium)

            availableStorageBytes?.let { bytes ->
                val freeMb = bytes / (1024L * 1024L)
                val freeText = if (freeMb >= 1024L) "${freeMb / 1024L} GB" else "${freeMb} MB"
                val canImportMinimumModel = LocalModelStore.canImportAtAvailableStorage(bytes)
                Text(
                    if (canImportMinimumModel) {
                        "There is enough free space to add the AI file."
                    } else {
                        "There is not enough free space to safely add the AI file. Free some storage and try again."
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
                ) { Text(if (storedModel == null) "Choose AI file" else "Choose another AI file") }
                OutlinedButton(
                    onClick = {
                        if (modelState.ready) {
                            picker.launch(arrayOf("*/*"))
                        } else if (LocalModelStore.removeImportedModel(context, selectedFormat)) {
                            storedModel = null
                            availableStorageBytes = LocalModelStore.availableStorageBytes(context)
                            status = "The saved AI file was removed from this phone."
                        } else {
                            status = "PhoenixOS could not remove the saved AI file."
                        }
                    },
                    enabled = storedModel != null && !modelState.loading && !modelState.generating && !importing,
                    modifier = Modifier.weight(1f)
                ) { Text(if (modelState.ready) "Switch AI file" else "Remove AI file") }
            }

            if (importing) {
                Text(importProgress.ifBlank { "Getting everything ready…" }, style = MaterialTheme.typography.labelSmall)
                TextButton(
                    onClick = {
                        status = "Stopping setup safely…"
                        importJob?.cancel()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Cancel setup") }
            }

            if (modelState.loading || modelLoadJob?.isActive == true) {
                if (selectedFormat == app.socialos.intelligence.LocalModelFormat.GGUF) {
                    Text(
                        "The native GGUF loader finishes its current load step before a cancel request can take effect.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = {
                        status = if (selectedFormat == app.socialos.intelligence.LocalModelFormat.GGUF) {
                            "Cancel requested; waiting for the current native load step to finish…"
                        } else {
                            "Cancelling model load…"
                        }
                        modelLoadJob?.cancel()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Cancel setup") }
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = if (modelState.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            modelState.error?.let {
                Text(
                    "PhoenixOS could not prepare the AI file. Try the recommended model or choose a smaller compatible file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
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
