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
import app.socialos.data.LocalAiChatTurn
import app.socialos.data.PersonInsightPromptContext
import app.socialos.data.SocialMessage
import app.socialos.intelligence.LocalContextBundle
import app.socialos.intelligence.LocalContextEngine
import app.socialos.intelligence.LocalMemoryEngine
import app.socialos.intelligence.ContextPreviewWindow
import app.socialos.intelligence.ContextMessageDirection
import app.socialos.intelligence.ConversationMemoryIndexer
import app.socialos.intelligence.ConversationMemoryIndexStage
import app.socialos.intelligence.MediaContextExcerpt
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
    var onboardingComplete by remember(context) {
        mutableStateOf(
            context.getSharedPreferences("phoenixos_ui", Context.MODE_PRIVATE)
                .getBoolean("onboarding_complete", false)
        )
    }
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
        replyGenerationJob?.cancel()
        replyGenerationJob = null
        replyRequestInProgress = false
        replyDrafts = emptyList()
        replyStatus = ""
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

    LaunchedEffect(workspaceLoadAttempt, localModelState.ready) {
        workspaceLoading = true
        workspaceLoadError = null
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
            if (initialContactId == null && selectedConversation == null && selectedContact == null && loaded.first.isNotEmpty()) {
                contextStatus = "Building local memory from all imported conversations…"
                var indexedThisPass = 0
                loaded.first.forEachIndexed { index, conversation ->
                    contextStatus = "Building local memory · conversation ${index + 1}/${loaded.first.size}"
                    val memoryIndex = ConversationMemoryIndexer.indexConversation(context, conversation.conversationKey) { progress ->
                        val stage = when (progress.stage) {
                            ConversationMemoryIndexStage.KEYWORDS -> "Indexing conversation topics"
                            ConversationMemoryIndexStage.SIGNALS -> "Indexing plans, decisions, preferences and milestones"
                        }
                        contextStatus = "${stage} · conversation ${index + 1}/${loaded.first.size} · ${progress.processedMessages} messages"
                    }
                    indexedThisPass += memoryIndex.processedThisRun
                }
                val allConversationKeys = loaded.first.map { it.conversationKey }.distinct()
                // Keep a bounded continuity sample from the newest non-empty chats,
                // but retrieve historical evidence across every imported conversation.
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
                loaded.third.distinctBy { it.contactId }.forEachIndexed { index, person ->
                    contextStatus = "Building people memory · person ${index + 1}/${loaded.third.distinctBy { it.contactId }.size}"
                    DatabaseAccess.scope.withAccess {
                        LocalMemoryEngine.buildPersonMemoryFromArchive(
                            archiveDao = LocalDatabase.get(context).archiveDao(),
                            contactId = person.contactId,
                            generateModelResponse = if (localModelState.ready) {
                                { prompt ->
                                    localModelRuntime.resetConversation()
                                    localModelRuntime.generate(prompt)
                                    val state = localModelRuntime.state.value
                                    if (state.error != null) "" else state.response
                                }
                            } else null
                        )
                    }
                }
                val personMemory = if (linkedPeople.isEmpty()) emptyList() else DatabaseAccess.scope.withAccess {
                    val archive = LocalDatabase.get(context).archiveDao()
                    linkedPeople.flatMap { person ->
                        archive.promptInsightsForContact(person.contactId).map { insight ->
                            LocalMemoryEngine.promptContextLine(person.contactName, insight)
                        }
                    }.filter { it.statement.isNotBlank() }.distinctBy { it.statement }.take(12)
                }
                val media = if (prepared.messages.isEmpty()) emptyList() else DatabaseAccess.scope.withAccess {
                    LocalDatabase.get(context).archiveDao().mediaContextForMessages(prepared.messages.map { it.id })
                }
                contextBundle = prepared.copy(
                    mediaContext = media.distinctBy { it.attachmentId }.take(6).map {
                        MediaContextExcerpt(it.senderLabel, it.mimeType, it.category, it.description, it.transcript)
                    },
                    personInsights = personMemory
                )
                contextStatus = if (prepared.messages.isEmpty()) {
                    "No usable messages were found in the imported archive yet."
                } else {
                    "Archive ready · ${indexedThisPass} new messages indexed across ${allConversationKeys.size} chats, ${prepared.messages.size} relevant/recent messages prepared for local AI."
                }
            }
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
            contextBundle = LocalContextBundle(emptyList(), 0, 0, emptyList(), 0)
            contextStatus = "Loading this person’s linked conversations and People memory automatically…"
            replyDrafts = emptyList()
            replyStatus = ""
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
            contextStatus = "Preparing ${person.displayName}'s linked conversations and People memory…"
            indexingProgress = "Loading linked message history…"
            try {
                val sourceData = DatabaseAccess.scope.withAccess {
                    val db = LocalDatabase.get(context)
                    db.archiveDao().linkedParticipants().filter { it.contactId == person.contactId } to
                        db.messageDao().contextMessagesForContact(person.contactId, 1_000)
                }
                if (!contextPreparationGuard.isCurrent(operationToken)) return@launch
                val links = sourceData.first
                val recent = sourceData.second
                if (links.isEmpty() || recent.isEmpty()) {
                    contextStatus = "No linked messages are available for this person yet. Check their sender links in People."
                    return@launch
                }
                val keys = links.map { it.conversationKey }.distinct()
                keys.forEachIndexed { index, key ->
                    indexingProgress = "Indexing linked conversation ${index + 1}/${keys.size}…"
                    ConversationMemoryIndexer.indexConversation(context, key) { progress ->
                        val stage = when (progress.stage) {
                            ConversationMemoryIndexStage.KEYWORDS -> "Indexing topics"
                            ConversationMemoryIndexStage.SIGNALS -> "Indexing plans and decisions"
                        }
                        if (contextPreparationGuard.isCurrent(operationToken)) {
                            indexingProgress = "${stage} · conversation ${index + 1}/${keys.size} · ${progress.processedMessages} messages"
                        }
                    }
                    if (!contextPreparationGuard.isCurrent(operationToken)) return@launch
                }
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
                val selected = LocalContextEngine.build(recent + historical, retrievalFocus, maxMessages = 32, maxCharacters = 8_000)
                DatabaseAccess.scope.withAccess {
                    LocalMemoryEngine.buildPersonMemoryFromArchive(
                        archiveDao = LocalDatabase.get(context).archiveDao(),
                        contactId = person.contactId,
                        generateModelResponse = if (localModelState.ready) {
                            { prompt ->
                                localModelRuntime.resetConversation()
                                localModelRuntime.generate(prompt)
                                val state = localModelRuntime.state.value
                                if (state.error != null) "" else state.response
                            }
                        } else null
                    )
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
                contextStatus = "Ready · ${selected.messages.size} messages across ${keys.size} linked chats · ${personInsights.size} People card memories attached."
                showSourceDetails = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (contextPreparationGuard.isCurrent(operationToken)) {
                    contextBundle = LocalContextBundle(emptyList(), 0, 0, emptyList(), 0)
                    contextStatus = error.message ?: "Couldn't prepare this person's linked context."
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
        if (false) {
        AnimatedVisibility(
            visible = !onboardingComplete,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth().animateContentSize(),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.74f)
                )
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("WELCOME TO PHOENIXOS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text("Your conversations, understood.", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Start by importing the chat history you choose, then load a compatible on-device model. PhoenixOS organises the context and helps you explore it in natural conversation.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LocalAiSetupStepRow(
                            title = "1. Import your chat history",
                            detail = "Choose WhatsApp, Meta exports or supported chat files.",
                            complete = conversations.isNotEmpty(),
                            actionLabel = "Import",
                            onClick = onImportHistory
                        )
                        LocalAiSetupStepRow(
                            title = "2. Load your local AI model",
                            detail = "Import a compatible .litertlm or .gguf model from Settings.",
                            complete = localModelState.ready,
                            actionLabel = "Set up",
                            onClick = { onNavigate("Settings") }
                        )
                        LocalAiSetupStepRow(
                            title = "3. Explore your people",
                            detail = "Review linked identities and confirmed relationships.",
                            complete = contacts.isNotEmpty(),
                            actionLabel = "Explore",
                            onClick = { onNavigate("People") }
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(
                            onClick = {
                                context.getSharedPreferences("phoenixos_ui", Context.MODE_PRIVATE)
                                    .edit().putBoolean("onboarding_complete", true).apply()
                                onboardingComplete = true
                            }
                        ) { Text("Got it") }
                    }
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (MaterialTheme.colorScheme.background == Color(0xFF090A0F)) 0.72f else 0.92f),
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("LOCAL AI", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text(
                        if (localModelState.ready) "Model ready" else if (localModelState.loading) "Loading model…" else "Set up your on-device model",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "${conversations.size} chats · ${contacts.size} people",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(onClick = onImportHistory, shape = RoundedCornerShape(12.dp)) {
                    Text("Open Chat")
                }
            }
        }

        AnimatedVisibility(visible = workspaceLoading || workspaceLoadError != null) {
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (workspaceLoading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Column(Modifier.weight(1f)) {
                        Text(if (workspaceLoading) "Loading local workspace…" else "Workspace unavailable", style = MaterialTheme.typography.labelLarge)
                        if (workspaceLoadError != null) Text(workspaceLoadError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    if (!workspaceLoading) TextButton(onClick = { workspaceLoadAttempt += 1 }) { Text("Retry") }
                }
            }
        }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Legacy manual context selectors are hidden; the chat panel below remains visible.
                if (false) {
                Text("YOUR CONTEXT", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text("Choose what PhoenixOS should focus on. Your imported history and automatically analysed People memories are brought in automatically.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    selectedContact?.displayName ?: selectedConversation?.displayLabel ?: "All imported conversations",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                OutlinedButton(
                    onClick = { contextControlsExpanded = !contextControlsExpanded },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (contextControlsExpanded) "Hide options" else "Personalise context") }
                AnimatedVisibility(visible = contextControlsExpanded || preparing) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                        contextBundle = LocalContextBundle(emptyList(), 0, 0, emptyList(), 0)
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
                                        contextBundle = LocalContextBundle(emptyList(), 0, 0, emptyList(), 0)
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
                                contextBundle = LocalContextBundle(emptyList(), 0, 0, emptyList(), 0)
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
                    OutlinedButton(
                        onClick = { personContextGeneration += 1 },
                        enabled = selectedContact != null && !preparing,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (preparing) "Updating…" else "Refresh linked People memory") }
                    Button(
                        onClick = {
                            val chosen = selectedConversation ?: return@Button
                            invalidateReplyContext()
                            contextBundle = LocalContextBundle(emptyList(), 0, 0, emptyList(), 0)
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
                                        contextBundle = LocalContextBundle(emptyList(), 0, 0, emptyList(), 0)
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
    
                    }
                }
                contextBundle?.let { bundle ->
                    OutlinedButton(
                        onClick = { showSourceDetails = !showSourceDetails },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (showSourceDetails) "Hide imported source details" else "View imported messages and People memory") }
                    AnimatedVisibility(visible = showSourceDetails) {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
    
                        }
                    }
                }
                }
                    ReplySuggestionsCard(
                        context = contextBundle ?: LocalContextBundle(emptyList(), 0, 0, emptyList(), 0),
                        runtime = localModelRuntime,
                        styleProfile = styleProfile,
                        replyLanguage = replyLanguage,
                        busy = workspaceLoading || preparing || chatSending || localModelState.generating ||
                            loadedChatSessionId != chatSessionId
                    )
                    Text("PhoenixOS", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("Ask about your conversations, people, plans or anything you want to understand.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (workspaceLoading || preparing || loadedChatSessionId != chatSessionId) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                when {
                                    workspaceLoading -> "Opening your private workspace…"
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
                            Text(if (localModelState.ready) "What would you like to understand?" else "Load your on-device model in Settings to start chatting.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                        chatMessages = chatMessages + LocalAiChatMessage(isUser = false, text = "I couldn't complete that response: " + (error.message ?: "local generation failed"))
                                    } finally {
                                        chatSending = false
                                    }
                                }
                            }
                        }, enabled = chatInput.isNotBlank() && localModelState.ready && !localModelState.generating && !chatSending && !workspaceLoading && !preparing && loadedChatSessionId == chatSessionId) { Text("Send") }
                    }
                    localModelState.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                }
            }

        // Workspace tiles stay in the side menu so the home screen remains a focused AI chat.
        if (false) {
        Text("EXPLORE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WorkspaceTile(
                icon = "▤",
                title = "Chat archive",
                detail = "Import and search chats",
                modifier = Modifier.weight(1f),
                onClick = { onNavigate("Chat") }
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
}


@Composable
internal fun LocalModelSettingsCard(localModelRuntime: LocalModelRuntimeAdapter) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val modelState by localModelRuntime.state.collectAsState()
    var selectedFormatId by rememberSaveable { mutableStateOf(if (modelState.modelName?.endsWith(".gguf", ignoreCase = true) == true) "gguf" else "litertlm") }
    val selectedFormat = if (selectedFormatId == "gguf") {
        app.socialos.intelligence.LocalModelFormat.GGUF
    } else {
        app.socialos.intelligence.LocalModelFormat.LITERT_LM
    }
    var storedModel by remember(context) {
        mutableStateOf(LocalModelStore.importedModel(context, app.socialos.intelligence.LocalModelFormat.LITERT_LM))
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
        mutableStateOf(if (storedModel != null) "A local model is stored on this device." else "Choose an engine and import a compatible model.")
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
                    val imported = LocalModelStore.importModel(context, uri) { copiedBytes, totalBytes ->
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
                    selectedFormatId = if (imported.extension.equals("gguf", ignoreCase = true)) "gguf" else "litertlm"
                    storedModel = imported
                    importProgress = ""
                    status = "Model imported and validated. Load it when you are ready."
                } catch (cancelled: CancellationException) {
                    storedModel = runCatching { LocalModelStore.importedModel(context, selectedFormat) }.getOrNull()
                    importProgress = ""
                    status = if (storedModel != null) {
                        "Import cancelled. The previous complete model remains available."
                    } else {
                        "Import cancelled. No complete model is currently stored for this engine."
                    }
                    throw cancelled
                } catch (memoryError: OutOfMemoryError) {
                    storedModel = runCatching { LocalModelStore.importedModel(context, selectedFormat) }.getOrNull()
                    importProgress = ""
                    status = "The device ran out of memory during model import. The staged file was discarded; free memory and try again."
                } catch (error: Exception) {
                    storedModel = runCatching { LocalModelStore.importedModel(context, selectedFormat) }.getOrNull()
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
                "PhoenixOS supports two local engines: Google LiteRT-LM for .litertlm models and llama.cpp for .gguf models. Both run on this device; no model downloads or conversation uploads are used. Only one model is active at a time.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedFormat == app.socialos.intelligence.LocalModelFormat.LITERT_LM,
                    onClick = {
                        selectedFormatId = "litertlm"
                        status = if (LocalModelStore.importedModel(context, app.socialos.intelligence.LocalModelFormat.LITERT_LM) != null) "LiteRT-LM model selected." else "No LiteRT-LM model is stored yet."
                    },
                    enabled = !modelState.ready && !modelState.loading && !modelState.generating && !importing,
                    label = { Text("LiteRT-LM") }
                )
                FilterChip(
                    selected = selectedFormat == app.socialos.intelligence.LocalModelFormat.GGUF,
                    onClick = {
                        selectedFormatId = "gguf"
                        status = if (LocalModelStore.importedModel(context, app.socialos.intelligence.LocalModelFormat.GGUF) != null) "GGUF model selected." else "No GGUF model is stored yet."
                    },
                    enabled = !modelState.ready && !modelState.loading && !modelState.generating && !importing,
                    label = { Text("GGUF · llama.cpp") }
                )
            }
            Text(
                if (selectedFormat == app.socialos.intelligence.LocalModelFormat.GGUF) {
                    "GGUF is loaded through the bundled llama.cpp CPU engine. Start with a small quantised chat/instruct model; not every architecture or chat template is supported. Context and batch settings are deliberately conservative for 4 GB devices."
                } else {
                    "LiteRT-LM accepts compatible .litertlm bundles. CPU inference is used for the current baseline."
                },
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
            } ?: Text("No model file stored for this engine.", style = MaterialTheme.typography.bodyMedium)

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
                ) { Text(if (storedModel == null) "Import model" else "Replace this model") }
                OutlinedButton(
                    onClick = {
                        if (LocalModelStore.removeImportedModel(context, selectedFormat)) {
                            storedModel = null
                            availableStorageBytes = LocalModelStore.availableStorageBytes(context)
                            status = "The selected engine's model and staged import files were removed."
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
                                status = "Loading model locally…"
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
                ) { Text(if (selectedFormat == app.socialos.intelligence.LocalModelFormat.GGUF) "Request cancel" else "Cancel model load") }
            }
            if (modelState.ready) {
                val activeEngine = if (modelState.modelName?.endsWith(".gguf", ignoreCase = true) == true) "GGUF · llama.cpp" else "LiteRT-LM"
                Text("Active engine: $activeEngine · ${modelState.modelName ?: "Local model"}", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            localModelRuntime.unload()
                            status = "Model unloaded and memory released. You can now switch engines or remove a model."
                        }
                    },
                    enabled = !modelState.generating && !modelState.loading,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Unload model to switch engines") }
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
