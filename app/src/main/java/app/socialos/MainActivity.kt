package app.socialos

import android.animation.ValueAnimator

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.animateContentSize
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.android.gms.tasks.Tasks
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.room.withTransaction
import app.socialos.connectors.ConnectorRegistry
import app.socialos.connectors.ImplementationStatus
import app.socialos.connectors.whatsapp.ImportedChatMessage
import app.socialos.connectors.whatsapp.WhatsAppExportParser
import app.socialos.connectors.whatsapp.WhatsAppSelfIdentityMatcher
import app.socialos.data.ArchivedAttachment
import app.socialos.data.ArchivedConversation
import app.socialos.data.ConversationParticipant
import app.socialos.data.ContactIdentity
import app.socialos.data.ParticipantContactLink
import app.socialos.data.MessageSource
import app.socialos.data.MediaObservation
import app.socialos.data.ParticipantAlias
import app.socialos.data.SocialMessage
import app.socialos.data.MessageOccurrenceTracker
import app.socialos.data.SourceImport
import app.socialos.data.UserIdentity
import app.socialos.data.WritingStyleReview
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import app.socialos.security.DatabaseKeyUnavailableException
import app.socialos.intelligence.CommunicationStyleAnalyzer
import app.socialos.intelligence.ConversationMemoryWorkQueue
import app.socialos.intelligence.PersonModelInsightAnalysisQueue
import app.socialos.intelligence.analyseRelationshipSuggestionsAfterImport
import app.socialos.intelligence.CommunicationStyleProfile
import app.socialos.intelligence.WritingStyleDeviation
import app.socialos.intelligence.WritingStyleDeviationAnalyzer
import app.socialos.intelligence.WritingStyleSampleParser
import app.socialos.intelligence.WritingStyleProfileSnapshotStore
import app.socialos.intelligence.LocalModelProviderRegistry
import app.socialos.intelligence.LocalModelRuntimeAdapter
import app.socialos.intelligence.ScreenshotChatParser
import app.socialos.intelligence.ScreenshotOcrLine
import app.socialos.intelligence.ScreenshotChatParseResult
import app.socialos.intelligence.ScreenshotReviewedMessage
import app.socialos.intelligence.ScreenshotChatImportMapper
import app.socialos.intelligence.ScreenshotPageProcessor
import app.socialos.intelligence.ScreenshotPageOrderEditor
import app.socialos.media.TemporaryMediaProcessor
import app.socialos.media.MediaZipMatch
import app.socialos.media.WhatsAppMediaZipImport
import app.socialos.media.LocalMediaImageAnalyzer
import app.socialos.media.LocalMediaVideoAnalyzer
import app.socialos.media.LocalDocumentTextExtractor
import app.socialos.media.LocalAudioTranscriptionAnalyzer
import app.socialos.media.LocalSpeechModelManager
import app.socialos.media.TemporaryMediaCacheCleanup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PhoenixOSHome() }
    }
}

private data class ConversationMatch(
    val conversation: ArchivedConversation,
    val selfSender: String?,
    val matchPercent: Int,
    val sharedParticipants: Int
)

private data class ImportPreview(
    val label: String,
    val messages: List<ImportedChatMessage>,
    val conversationKey: String,
    val contentHash: String,
    val matches: List<ConversationMatch> = emptyList(),
    val savedIdentityName: String? = null,
    val savedSelfSender: String? = null
) {
    val participants: List<Pair<String, Int>>
        get() = messages.groupingBy { it.sender }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key to it.value }
}

private data class ImportSaveResult(val insertedMessages: Int, val alreadyImported: Boolean, val conversationKey: String? = null)


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhoenixOSHome() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localModelRuntime = remember(context) {
        LocalModelProviderRegistry.createRuntime(context.applicationContext)
    }
    val localModelState by localModelRuntime.state.collectAsState()
    DisposableEffect(localModelRuntime) {
        onDispose { localModelRuntime.close() }
    }
    var importStatus by remember { mutableStateOf("Choose a WhatsApp .txt export to inspect.") }
    var importing by remember { mutableStateOf(false) }
    var importedCount by remember { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf<ImportPreview?>(null) }
    var mediaZipUri by remember { mutableStateOf<Uri?>(null) }
    var mediaZipMatches by remember { mutableStateOf<Map<String, MediaZipMatch>>(emptyMap()) }
    var mediaZipStatus by remember { mutableStateOf("Optional: select the companion ZIP to match exported photos, videos and other files.") }
    var pendingMedia by remember { mutableStateOf<List<ArchivedAttachment>>(emptyList()) }
    var mediaAnalysisBusyId by remember { mutableStateOf<String?>(null) }
    var mediaAnalysisStatus by remember { mutableStateOf("") }
    var mediaRefreshToken by remember { mutableIntStateOf(0) }
    var selectedSelf by remember { mutableStateOf("") }
    var selectedExistingConversationKey by remember { mutableStateOf("") }
    var preferredName by remember { mutableStateOf("") }
    var appearanceMode by remember {
        mutableStateOf(
            context.getSharedPreferences("phoenixos_ui", Context.MODE_PRIVATE)
                .getString("appearance_mode", null)
                ?: if (context.getSharedPreferences("phoenixos_ui", Context.MODE_PRIVATE).getBoolean("dark_mode", true)) "dark" else "light"
        )
    }
    val systemDarkMode = isSystemInDarkTheme()
    val darkMode = when (appearanceMode) {
        "light" -> false
        "dark" -> true
        else -> systemDarkMode
    }
    var styleProfile by remember { mutableStateOf<CommunicationStyleProfile?>(null) }
    var styleScanConversations by remember { mutableStateOf<List<ArchivedConversation>>(emptyList()) }
    var selectedStyleScanKey by remember { mutableStateOf("") }
    var styleScanMenuExpanded by remember { mutableStateOf(false) }
    var styleDeviation by remember { mutableStateOf<WritingStyleDeviation?>(null) }
    var styleScanStatus by remember { mutableStateOf("") }
    var styleScanning by remember { mutableStateOf(false) }
    var styleReviewCandidates by remember { mutableStateOf<List<SocialMessage>>(emptyList()) }
    var styleReviewDecisions by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var styleReviewRecent by remember { mutableStateOf<List<SocialMessage>>(emptyList()) }
    var styleReviewCursorAt by remember { mutableLongStateOf(0L) }
    var styleReviewCursorId by remember { mutableLongStateOf(0L) }
    var styleReviewHasMore by remember { mutableStateOf(false) }
    var styleReviewLoadingMore by remember { mutableStateOf(false) }
    var styleReviewLoadStatus by remember { mutableStateOf("") }
    var styleReviewSavingIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var styleReviewActionStatus by remember { mutableStateOf("") }
    var screenshotOcrText by remember { mutableStateOf("") }
    var screenshotOcrStatus by remember { mutableStateOf("") }
    var screenshotOcrBusy by remember { mutableStateOf(false) }
    var manualStyleSampleText by remember { mutableStateOf("") }
    var screenshotPages by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var screenshotChatParse by remember { mutableStateOf<ScreenshotChatParseResult?>(null) }
    var screenshotReviewedMessages by remember { mutableStateOf<List<ScreenshotReviewedMessage>>(emptyList()) }
    var screenshotChatTitle by remember { mutableStateOf("") }
    var screenshotChatKind by remember { mutableStateOf("unconfirmed") }
    var screenshotChatContacts by remember { mutableStateOf<List<ContactIdentity>>(emptyList()) }
    var screenshotSelectedContactId by remember { mutableStateOf("") }
    var screenshotNewPersonName by remember { mutableStateOf("") }
    var screenshotContactMenuExpanded by remember { mutableStateOf(false) }
    var screenshotChatImportBusy by remember { mutableStateOf(false) }
    var screenshotChatImportStatus by remember { mutableStateOf("") }
    var screenshotSequenceWarnings by remember { mutableStateOf<List<String>>(emptyList()) }
    var screenshotOverlapRemoved by remember { mutableIntStateOf(0) }
    var databaseRecoveryError by remember { mutableStateOf("") }
    var speechModelInstalled by remember { mutableStateOf(false) }
    var speechTranscriptionEnabled by remember { mutableStateOf(false) }
    var speechLanguage by remember { mutableStateOf("auto") }
    var speechModelBusy by remember { mutableStateOf(false) }
    var speechModelStatus by remember { mutableStateOf("Speech transcription is off until you install a local model and enable it.") }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    var selectedSection by remember { mutableStateOf("Local AI") }
    var requestedProfileId by remember { mutableStateOf<String?>(null) }
    var requestedAiContactId by remember { mutableStateOf<String?>(null) }
    var requestedMapContactId by remember { mutableStateOf<String?>(null) }
    val navigationItems = listOf("Local AI", "Chat", "People", "Relationship Map", "Communication Profile", "Settings")

    SideEffect {
        context.getSharedPreferences("phoenixos_ui", Context.MODE_PRIVATE).edit()
            .putString("appearance_mode", appearanceMode)
            .apply()
    }
    LaunchedEffect(localModelState.ready, selectedSection) {
        // Archive indexing and deterministic People analysis do not need a model.
        // Semantic extraction uses the shared model only when neither chat surface is active.
        if (selectedSection == "Local AI" || selectedSection == "Chat") return@LaunchedEffect
        while (true) {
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
                // Durable work remains queued; retry on the next bounded wake-up.
            }
            delay(60_000L)
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            TemporaryMediaProcessor.deleteAbandonedTemporaryFiles(context.cacheDir)
            WhatsAppMediaZipImport.deleteAbandonedTemporaryArchives(context.cacheDir)
            TemporaryMediaCacheCleanup.deleteStaleTemporaryFiles(context.cacheDir)
            ConversationMemoryWorkQueue.reconcileAndDrain(context.applicationContext)
            PersonModelInsightAnalysisQueue.reconcile(context.applicationContext)
        }
        val startup = runCatchingCancellable { analyzeTrustedCommunicationStyle(context) }
        startup.onSuccess { styleProfile = it }
        startup.exceptionOrNull()?.let { error ->
            if (error is DatabaseKeyUnavailableException) {
                databaseRecoveryError = error.message ?: "The encrypted local archive could not be unlocked."
            }
        }
    }

    fun changeStyleReviewDecision(message: SocialMessage, decision: String?) {
        if (message.id in styleReviewSavingIds) return
        styleReviewSavingIds = styleReviewSavingIds + message.id
        styleReviewActionStatus = ""
        scope.launch {
            try {
                val refreshed = persistStyleReviewDecision(context, message.id, decision)
                if (decision == null) {
                    styleReviewDecisions = styleReviewDecisions - message.id
                    val page = refreshed.unreviewedPage.orEmpty()
                    styleReviewCandidates = page.take(20)
                    page.take(20).lastOrNull()?.let {
                        styleReviewCursorAt = it.receivedAt
                        styleReviewCursorId = it.id
                    }
                    styleReviewHasMore = page.size > 20
                } else {
                    styleReviewDecisions = styleReviewDecisions + (message.id to decision)
                    styleReviewCandidates = styleReviewCandidates.filterNot { it.id == message.id }
                }
                styleReviewRecent = refreshed.recent
                val refreshedProfile = withContext(Dispatchers.Default) {
                    CommunicationStyleAnalyzer.analyze(refreshed.trustedMessages)
                }
                val snapshotSaved = persistWritingStyleProfileSnapshot(context, refreshed.trustedMessages, refreshedProfile)
                styleProfile = refreshedProfile
                if (!snapshotSaved) styleReviewActionStatus = "Decision saved; the local profile snapshot will rebuild on the next refresh."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                styleReviewActionStatus = "Could not save that review decision. Please try again."
            } finally {
                styleReviewSavingIds = styleReviewSavingIds - message.id
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(24L * 60L * 60L * 1000L)
            withContext(Dispatchers.IO) {
                TemporaryMediaCacheCleanup.deleteStaleTemporaryFiles(context.cacheDir)
            }
        }
    }

    LaunchedEffect(screenshotChatParse) {
        if (screenshotChatParse?.isLikelyChat == true && databaseRecoveryError.isBlank()) {
            screenshotChatContacts = DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context).archiveDao().contacts()
            }
        }
    }

    LaunchedEffect(selectedSection, mediaRefreshToken) {
        if (selectedSection == "Chat" && databaseRecoveryError.isBlank()) {
            pendingMedia = DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context).archiveDao().pendingMediaAttachments(100)
            }
        }
    }

    LaunchedEffect(selectedSection) {
        if (selectedSection == "Communication Profile" && databaseRecoveryError.isBlank()) {
            val profileData = DatabaseAccess.scope.withAccess {
                val archive = LocalDatabase.get(context).archiveDao()
                val dao = LocalDatabase.get(context).messageDao()
                CommunicationProfileLoadData(
                    conversations = archive.conversations(),
                    styleMessages = dao.trustedOutgoingForStyleAnalysis(),
                    firstPage = dao.firstUnreviewedOutgoingStyleReviewPage(),
                    recent = dao.recentlyReviewedOutgoingForStyleReview(),
                    decisions = dao.writingStyleReviews().associate { it.messageId to it.decision }
                )
            }
            styleScanConversations = profileData.conversations
            val loadedProfile = withContext(Dispatchers.Default) {
                CommunicationStyleAnalyzer.analyze(profileData.styleMessages)
            }
            persistWritingStyleProfileSnapshot(context, profileData.styleMessages, loadedProfile)
            styleProfile = loadedProfile
            val firstPage = profileData.firstPage
            styleReviewCandidates = firstPage.take(20)
            val cursor = styleReviewCandidates.lastOrNull()
            styleReviewCursorAt = cursor?.receivedAt ?: 0L
            styleReviewCursorId = cursor?.id ?: 0L
            styleReviewHasMore = firstPage.size > 20
            styleReviewRecent = profileData.recent
            styleReviewDecisions = profileData.decisions
            if (selectedStyleScanKey.isBlank()) selectedStyleScanKey = styleScanConversations.firstOrNull()?.conversationKey.orEmpty()
        }
    }

    LaunchedEffect(Unit) {
        speechModelInstalled = withContext(Dispatchers.IO) {
            LocalSpeechModelManager.isModelInstalled(context)
        }
        speechTranscriptionEnabled = LocalSpeechModelManager.restoreIfEnabled(context)
        speechLanguage = LocalSpeechModelManager.selectedLanguage(context)
        speechModelStatus = when {
            speechTranscriptionEnabled -> "Offline speech transcription is enabled."
            speechModelInstalled -> "Multilingual Whisper Tiny is installed. Transcription remains off until enabled."
            else -> "No local speech model is installed. Audio remains metadata-only."
        }
    }

    val speechModelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                speechModelBusy = true
                speechModelStatus = "Importing and validating the model locally…"
                val wasEnabled = speechTranscriptionEnabled
                if (wasEnabled) {
                    runCatchingCancellable { LocalSpeechModelManager.setTranscriptionEnabled(context, false) }
                    speechTranscriptionEnabled = false
                }
                val imported = runCatchingCancellable { LocalSpeechModelManager.importModel(context, uri) }
                if (imported.isSuccess) {
                    speechModelInstalled = true
                    if (wasEnabled) {
                        val activated = runCatchingCancellable {
                            LocalSpeechModelManager.setTranscriptionEnabled(context, true)
                        }
                        speechTranscriptionEnabled = activated.getOrDefault(false)
                        speechModelStatus = if (speechTranscriptionEnabled) {
                            "Model replaced and offline transcription re-enabled."
                        } else {
                            "Model imported. Transcription is off; activation needs attention."
                        }
                    } else {
                        speechModelStatus = "Model imported successfully. Enable transcription when ready."
                    }
                } else {
                    if (wasEnabled) {
                        speechTranscriptionEnabled = runCatchingCancellable {
                            LocalSpeechModelManager.setTranscriptionEnabled(context, true)
                        }.getOrDefault(false)
                    }
                    speechModelStatus = imported.exceptionOrNull()?.message
                        ?: "The selected model archive could not be imported."
                }
                speechModelBusy = false
            }
        }
    }

    val screenshotLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            screenshotPages = uris
            screenshotChatParse = null
            screenshotReviewedMessages = emptyList()
            screenshotSequenceWarnings = emptyList()
            screenshotOverlapRemoved = 0
            screenshotOcrStatus = "Arrange the selected pages in chronological order, then start local OCR."
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                importing = true
                preview = null
                mediaZipUri = null
                mediaZipMatches = emptyMap()
                mediaZipStatus = "Optional: select the companion ZIP to match exported media."
                importStatus = "Reading and identifying participants on this device…"
                val parsedExport = withContext(Dispatchers.IO) {
                    runCatchingCancellable { readWhatsAppExport(context, uri) }
                }
                val result = if (parsedExport.isSuccess) {
                    val parsed = parsedExport.getOrThrow()
                    runCatchingCancellable {
                        DatabaseAccess.scope.withAccess {
                        val archive = LocalDatabase.get(context).archiveDao()
                        val identity = archive.identity()
                        val incomingLabels = parsed.participants.map { it.first }
                        val incomingNormalized = incomingLabels.map(::normalizeParticipantLabel).toSet()
                        val existingConversations = archive.conversations()
                            .filter { it.platform.equals("WhatsApp", ignoreCase = true) }
                        val confirmedSelfAliases = existingConversations.flatMap { conversation ->
                            archive.aliasesForConversation(conversation.conversationKey)
                                .filter { it.isSelf }
                                .map { it.senderLabel }
                        }
                        val inferredSelfSender = WhatsAppSelfIdentityMatcher.findConfirmedSelfSender(
                            incomingSenderLabels = incomingLabels,
                            previouslyConfirmedSelfSenderLabels = confirmedSelfAliases
                        )
                        val matches = existingConversations
                            .mapNotNull { conversation ->
                                val existingLabels = archive.participants(conversation.conversationKey)
                                    .map { it.senderLabel }
                                val existingNormalized = existingLabels.map(::normalizeParticipantLabel).toSet()
                                val shared = incomingNormalized.intersect(existingNormalized).size
                                val union = incomingNormalized.union(existingNormalized).size
                                val percent = if (union == 0) 0 else (shared * 100 / union)
                                if (shared == 0 || percent < 50) null else {
                                    ConversationMatch(
                                        conversation = conversation,
                                        selfSender = archive.aliasesForConversation(conversation.conversationKey)
                                            .firstOrNull { it.isSelf }?.senderLabel,
                                        matchPercent = percent,
                                        sharedParticipants = shared
                                    )
                                }
                            }
                            .sortedWith(compareByDescending<ConversationMatch> { it.matchPercent }
                                .thenByDescending { it.sharedParticipants }
                                .thenByDescending { it.conversation.lastImportedAt })
                            .take(5)
                        val matchedSelfSender = matches.singleOrNull()?.selfSender?.let { savedLabel ->
                            incomingLabels.singleOrNull {
                                normalizeParticipantLabel(it) == normalizeParticipantLabel(savedLabel)
                            }
                        }
                        parsed.copy(
                            matches = matches,
                            savedIdentityName = identity?.preferredName,
                            savedSelfSender = matchedSelfSender ?: inferredSelfSender
                        )
                        }
                    }
                } else {
                    Result.failure(parsedExport.exceptionOrNull() ?: IllegalStateException("WhatsApp export parsing failed."))
                }
                result.onSuccess { parsed ->
                    preview = parsed
                    selectedExistingConversationKey = ""
                    selectedSelf = parsed.savedSelfSender.orEmpty()
                    preferredName = parsed.savedIdentityName.orEmpty()
                    importStatus = "Found ${parsed.messages.size} messages and ${parsed.participants.size} participant labels. Nothing has been saved yet."
                }.onFailure { error ->
                    importStatus = error.message ?: "Import preview failed. Please try another text export."
                }
                importing = false
            }
        }
    }

    val mediaZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null && preview != null) {
            scope.launch {
                importing = true
                mediaZipStatus = "Inspecting the companion ZIP locally…"
                val result = withContext(Dispatchers.IO) {
                    runCatchingCancellable {
                        val matches = WhatsAppMediaZipImport.inspect(
                            context, uri, preview!!.messages.flatMap { it.attachmentFileNames }.distinct()
                        )
                        val persisted = runCatchingCancellable {
                            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }.isSuccess
                        matches to persisted
                    }
                }
                result.onSuccess { (matches, persisted) ->
                    mediaZipMatches = matches
                    mediaZipUri = if (persisted) uri else null
                    val matched = matches.values.count { it is MediaZipMatch.Available }
                    val missing = matches.values.count { it is MediaZipMatch.Missing }
                    val ambiguous = matches.values.count { it is MediaZipMatch.Ambiguous }
                    val rejected = matches.values.count { it is MediaZipMatch.Rejected }
                    mediaZipStatus = buildString {
                        append("Matched $matched attachment names.")
                        if (missing > 0) append(" $missing not found.")
                        if (ambiguous > 0) append(" $ambiguous have duplicate filenames.")
                        if (rejected > 0) append(" $rejected were rejected by safety checks.")
                        if (!persisted) append(" Persistent file access was not granted; these matches cannot be linked for later analysis.")
                        else append(" The ZIP stays in its original location; PhoenixOS stores only its authorised URI and match metadata.")
                    }
                }.onFailure { error ->
                    mediaZipMatches = emptyMap()
                    mediaZipUri = null
                    mediaZipStatus = error.message ?: "Could not inspect this ZIP safely."
                }
                importing = false
            }
        }
    }

    val phoenixDark = darkColorScheme(
        primary = Color(0xFFB99AFF), onPrimary = Color(0xFF24123F),
        secondary = Color(0xFF80DCEB), onSecondary = Color(0xFF062C35),
        tertiary = Color(0xFFE6A0FF), background = Color(0xFF090A0F),
        surface = Color(0xE611131B), surfaceVariant = Color(0xC51B1E2A),
        onSurface = Color(0xFFF4F1FA), onSurfaceVariant = Color(0xFFB7B4C4),
        outline = Color(0xFF393747), surfaceTint = Color(0xFFB99AFF),
        surfaceContainerLowest = Color(0xFF0C0D13),
        surfaceContainerLow = Color(0xC511131B),
        surfaceContainer = Color(0xB51B1E2A),
        surfaceContainerHigh = Color(0xC51B1E2A),
        surfaceContainerHighest = Color(0xD5222431)
    )
    val phoenixLight = lightColorScheme(
        primary = Color(0xFF6844B8), onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF087E91), tertiary = Color(0xFF9146A8),
        background = Color(0xFFF6F4FA), surface = Color(0xFFFFFDFF),
        surfaceVariant = Color(0xFFECE8F3), outline = Color(0xFFD0CADB),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xF8FFFDFF),
        surfaceContainer = Color(0xF2F4F0F8),
        surfaceContainerHigh = Color(0xEAECE8F3),
        surfaceContainerHighest = Color(0xE0E5E0EC)
    )
    val phoenixShapes = Shapes(
        extraSmall = RoundedCornerShape(10.dp),
        small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(20.dp),
        large = RoundedCornerShape(26.dp),
        extraLarge = RoundedCornerShape(32.dp)
    )
    MaterialTheme(colorScheme = if (darkMode) phoenixDark else phoenixLight, shapes = phoenixShapes) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.phoenixos_brand_art),
                        contentDescription = "PhoenixOS phoenix emblem",
                        modifier = Modifier.size(58.dp),
                        contentScale = ContentScale.Fit
                    )
                    Text("PhoenixOS", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Text("Your space", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                Text("WORKSPACE", modifier = Modifier.padding(start = 24.dp, top = 18.dp, bottom = 8.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                navigationItems.forEach { destination ->
                    val glyph = when (destination) {
                        "Local AI" -> "✦"
                        "Chat" -> "▤"
                        "People" -> "◎"
                        "Relationship Map" -> "⌘"
                        "Communication Profile" -> "◈"
                        else -> "⚙"
                    }
                    val animationsEnabled = ValueAnimator.areAnimatorsEnabled()
                    val iconScale by animateFloatAsState(
                        targetValue = NavigationMotion.navigationIconScale(selectedSection == destination, animationsEnabled),
                        animationSpec = if (animationsEnabled) tween(durationMillis = 180) else snap(),
                        label = "navigation-icon-selection-scale"
                    )
                    NavigationDrawerItem(
                        icon = {
                            Text(
                                glyph,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                            )
                        },
                        label = { Text(destination, fontWeight = if (selectedSection == destination) FontWeight.SemiBold else FontWeight.Normal) },
                        selected = selectedSection == destination,
                        onClick = { selectedSection = destination; scope.launch { drawerState.close() } },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                }
            }
        }
    ) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
        TopAppBar(
            navigationIcon = { IconButton(onClick = { scope.launch { drawerState.open() } }, modifier = Modifier.semantics { contentDescription = "Open navigation menu" }) { Text("☰") } },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        painter = painterResource(R.drawable.phoenixos_brand_art),
                        contentDescription = "PhoenixOS phoenix emblem",
                        modifier = Modifier.size(34.dp),
                        contentScale = ContentScale.Fit
                    )
                    Column {
                        AnimatedContent(targetState = selectedSection, label = "Phoenix app section title") { section ->
                            Text(section, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            },
            actions = { TextButton(onClick = { selectedSection = "Settings" }) { Text("Settings") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (darkMode) 0.78f else 1f))
        )
    }) { padding ->
        AnimatedContent(targetState = selectedSection, label = "Phoenix destination transition") { section ->
            LazyColumn(
            modifier = Modifier.fillMaxSize()
                .background(
                    if (darkMode) Brush.linearGradient(
                        listOf(Color(0xFF171225), Color(0xFF090A0F), Color(0xFF0C1820))
                    ) else SolidColor(MaterialTheme.colorScheme.background)
                )
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (databaseRecoveryError.isNotBlank()) item {
                ElevatedCard {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Encrypted archive needs recovery", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                        Text(databaseRecoveryError, style = MaterialTheme.typography.bodySmall)
                        Text("Do not uninstall PhoenixOS, clear app storage, or install a reset build while this is unresolved. The app has deliberately refused to create a new empty archive.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (section != "Local AI" && databaseRecoveryError.isBlank()) item {
                PhoenixSectionHeader(
                    section = section,
                    actionLabel = if (section == "Chat") "Import chat" else null,
                    onAction = { importLauncher.launch(arrayOf("text/plain", "application/octet-stream")) }
                )
            }
            if (section == "Chat" && databaseRecoveryError.isBlank()) item {
                ElevatedCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Add a chat to PhoenixOS", style = MaterialTheme.typography.titleMedium)
                        Text("Your earlier chats stay safe. PhoenixOS adds this chat and starts organising it automatically.")
                        Button(
                            onClick = { importLauncher.launch(arrayOf("text/plain", "application/octet-stream")) },
                            enabled = !importing,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (importing) "Inspecting export…" else "Choose a WhatsApp chat file") }
                        if (importing) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(importStatus, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (section == "Chat" && databaseRecoveryError.isBlank()) item {
                AndroidSmsBackupImportCard(onConversationsImported = { conversationKeys ->
                    scope.launch(Dispatchers.IO) {
                        conversationKeys.forEach { key ->
                            runCatchingCancellable {
                                analyseRelationshipSuggestionsAfterImport(context.applicationContext, key, localModelRuntime)
                            }
                        }
                    }
                })
            }
            if (section == "Chat" && databaseRecoveryError.isBlank()) item {
                MetaMessageImportCard(onConversationsImported = { conversationKeys ->
                    scope.launch(Dispatchers.IO) {
                        conversationKeys.forEach { key ->
                            runCatchingCancellable {
                                analyseRelationshipSuggestionsAfterImport(context.applicationContext, key, localModelRuntime)
                            }
                        }
                    }
                })
            }
            if (section == "Chat") item {
                ElevatedCard {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Add a chat from screenshots", style = MaterialTheme.typography.titleMedium)
                        Text("PhoenixOS reads the conversation from your screenshots. Only the messages you confirm are saved; the screenshot images are not kept.")
                        Button(
                            onClick = { screenshotLauncher.launch(arrayOf("image/*")) },
                            enabled = !screenshotOcrBusy && !screenshotChatImportBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (screenshotOcrBusy) "Reading screenshot…" else "Choose screenshot pages") }
                        if (screenshotPages.isNotEmpty()) {
                            Text("Page order · first page to last page", style = MaterialTheme.typography.titleSmall)
                            Text("If the pages are out of order, use Up and Down to put them in reading order.")
                            screenshotPages.forEachIndexed { index, uri ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Page ${index + 1}", modifier = Modifier.weight(1f))
                                    TextButton(
                                        onClick = {
                                            screenshotPages = ScreenshotPageOrderEditor.move(screenshotPages, index, -1)
                                        },
                                        enabled = index > 0 && !screenshotOcrBusy
                                    ) { Text("Up") }
                                    TextButton(
                                        onClick = {
                                            screenshotPages = ScreenshotPageOrderEditor.move(screenshotPages, index, 1)
                                        },
                                        enabled = index < screenshotPages.lastIndex && !screenshotOcrBusy
                                    ) { Text("Down") }
                                    TextButton(
                                        onClick = {
                                            screenshotPages = screenshotPages.toMutableList().also { it.removeAt(index) }
                                        },
                                        enabled = !screenshotOcrBusy
                                    ) { Text("Remove") }
                                }
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        screenshotOcrBusy = true
                                        screenshotOcrStatus = "Reading ${screenshotPages.size} pages locally in the order shown…"
                                        screenshotSequenceWarnings = emptyList()
                                        screenshotOverlapRemoved = 0
                                        val orderedPages = screenshotPages.toList()
                                        val result = runCatchingCancellable {
                                            ScreenshotPageProcessor.extract(context, orderedPages)
                                        }
                                        result.onSuccess { extracted ->
                                            screenshotOcrText = extracted.text
                                            screenshotChatParse = extracted.parse
                                            screenshotReviewedMessages = extracted.stitched.messages
                                            screenshotSequenceWarnings = extracted.stitched.warnings
                                            screenshotOverlapRemoved = extracted.stitched.removedOverlapRows
                                            screenshotChatTitle = extracted.parse.headerCandidate.orEmpty()
                                            screenshotChatKind = "unconfirmed"
                                            screenshotSelectedContactId = ""
                                            // Use the detected chat header as the default new-person name.
                                            // The user only edits this when the header is missing or wrong.
                                            screenshotNewPersonName = extracted.parse.headerCandidate.orEmpty()
                                            screenshotPages = emptyList()
                                            screenshotOcrStatus = if (extracted.text.isBlank()) {
                                                "No readable text was found. Try clearer screenshots."
                                            } else if (extracted.parse.isLikelyChat) {
                                                "Read ${orderedPages.size} page(s) in your chosen order. Review every message and proposed sender side before importing."
                                            } else {
                                                "Text was extracted, but the combined pages could not be identified confidently as a chat."
                                            }
                                        }.onFailure { error ->
                                            screenshotOcrStatus = error.message ?: "Could not read these screenshots."
                                        }
                                        screenshotOcrBusy = false
                                    }
                                },
                                enabled = !screenshotOcrBusy && screenshotPages.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (screenshotOcrBusy) "Reading pages…" else "Run local OCR in this order") }
                        }
                        if (screenshotOcrStatus.isNotBlank()) Text(screenshotOcrStatus, style = MaterialTheme.typography.bodySmall)
                        if (screenshotOverlapRemoved > 0) Text("Removed $screenshotOverlapRemoved repeated message line(s) that appeared on more than one page.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        screenshotSequenceWarnings.forEach { warning -> Text(warning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                        screenshotChatParse?.let { parsed ->
                            if (!parsed.isLikelyChat) {
                                parsed.warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                            } else {
                                OutlinedTextField(
                                    value = screenshotChatTitle,
                                    onValueChange = { value ->
                                        val previousTitle = screenshotChatTitle
                                        screenshotChatTitle = value
                                        if (screenshotNewPersonName.isBlank() || screenshotNewPersonName == previousTitle) {
                                            screenshotNewPersonName = value
                                        }
                                    },
                                    label = { Text("Chat name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text("Is this chat with one person or a group?")
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = screenshotChatKind == "one_to_one",
                                        onClick = { screenshotChatKind = "one_to_one" },
                                        label = { Text("One person") }
                                    )
                                    FilterChip(
                                        selected = screenshotChatKind == "group",
                                        onClick = { screenshotChatKind = "group" },
                                        label = { Text("Group") }
                                    )
                                }
                                if (screenshotChatKind == "one_to_one") {
                                    Text("Who is the other person in this chat? Choose someone you already know, or keep the suggested name to create a new person.")
                                    val exactNameMatch = screenshotChatContacts.firstOrNull {
                                        normalizeParticipantLabel(it.displayName) == normalizeParticipantLabel(screenshotChatTitle)
                                    }
                                    if (exactNameMatch != null) {
                                        Text(
                                            "We found ${exactNameMatch.displayName} in your People list. Select them if this is the same person; otherwise keep the new name.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Box {
                                        Button(onClick = { screenshotContactMenuExpanded = true }) {
                                            Text(
                                                screenshotChatContacts.firstOrNull { it.contactId == screenshotSelectedContactId }?.displayName
                                                    ?: "Use an existing person"
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = screenshotContactMenuExpanded,
                                            onDismissRequest = { screenshotContactMenuExpanded = false }
                                        ) {
                                            screenshotChatContacts.forEach { person ->
                                                DropdownMenuItem(
                                                    text = { Text(person.displayName) },
                                                    onClick = {
                                                        screenshotSelectedContactId = person.contactId
                                                        screenshotNewPersonName = ""
                                                        screenshotContactMenuExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = screenshotNewPersonName,
                                        onValueChange = {
                                            screenshotNewPersonName = it
                                            if (it.isNotBlank()) screenshotSelectedContactId = ""
                                        },
                                        label = { Text("New person name") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else if (screenshotChatKind == "group") {
                                    Text(
                                        "PhoenixOS can save this group chat, but the screenshot does not clearly show which person sent each incoming message. Those messages will stay unassigned until you link the people.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                } else {
                                    Text("Choose whether this is a chat with one person or a group.", style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    "Check the messages and fix any text or order that looks wrong. PhoenixOS uses the screenshot layout to suggest which side sent each message.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                screenshotReviewedMessages.forEachIndexed { index, message ->
                                    Column(
                                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = message.text,
                                            onValueChange = { edited ->
                                                screenshotReviewedMessages = screenshotReviewedMessages.toMutableList().also {
                                                    it[index] = it[index].copy(text = edited)
                                                }
                                            },
                                            label = { Text("Message ${index + 1}") },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        TextButton(
                                            onClick = {
                                                val next = when (message.side) {
                                                    app.socialos.intelligence.ScreenshotMessageSide.INCOMING -> app.socialos.intelligence.ScreenshotMessageSide.OUTGOING
                                                    app.socialos.intelligence.ScreenshotMessageSide.OUTGOING -> app.socialos.intelligence.ScreenshotMessageSide.UNCERTAIN
                                                    app.socialos.intelligence.ScreenshotMessageSide.UNCERTAIN -> app.socialos.intelligence.ScreenshotMessageSide.INCOMING
                                                }
                                                screenshotReviewedMessages = screenshotReviewedMessages.toMutableList().also {
                                                    it[index] = it[index].copy(side = next)
                                                }
                                            }
                                        ) {
                                            Text(
                                                when (message.side) {
                                                    app.socialos.intelligence.ScreenshotMessageSide.INCOMING -> "Incoming side · tap to change"
                                                    app.socialos.intelligence.ScreenshotMessageSide.OUTGOING -> "Outgoing side · tap to change"
                                                    app.socialos.intelligence.ScreenshotMessageSide.UNCERTAIN -> "Uncertain · tap to resolve"
                                                }
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(
                                                onClick = {
                                                    screenshotReviewedMessages =
                                                        app.socialos.intelligence.ScreenshotChatSequenceEditor.move(
                                                            screenshotReviewedMessages, index, -1
                                                        )
                                                },
                                                enabled = index > 0
                                            ) { Text("Move up") }
                                            TextButton(
                                                onClick = {
                                                    screenshotReviewedMessages =
                                                        app.socialos.intelligence.ScreenshotChatSequenceEditor.move(
                                                            screenshotReviewedMessages, index, 1
                                                        )
                                                },
                                                enabled = index < screenshotReviewedMessages.lastIndex
                                            ) { Text("Move down") }
                                            TextButton(
                                                onClick = {
                                                    screenshotReviewedMessages =
                                                        app.socialos.intelligence.ScreenshotChatSequenceEditor.remove(
                                                            screenshotReviewedMessages, index
                                                        )
                                                }
                                            ) { Text("Remove row") }
                                        }
                                    }
                                }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            screenshotChatImportBusy = true
                                            screenshotChatImportStatus = "Saving reviewed messages to the encrypted local archive…"
                                            val result = runCatchingCancellable {
                                                withContext(Dispatchers.IO) {
                                                    saveScreenshotChatImport(
                                                        context,
                                                        screenshotChatTitle,
                                                        screenshotChatKind,
                                                        screenshotReviewedMessages,
                                                        screenshotSelectedContactId,
                                                        screenshotNewPersonName
                                                    )
                                                }
                                            }
                                            result.onSuccess { saved ->
                                                saved.conversationKey?.let { importedConversationKey ->
                                                    scope.launch(Dispatchers.IO) {
                                                        runCatchingCancellable {
                                                            ConversationMemoryWorkQueue.enqueueAndDrain(
                                                                context.applicationContext,
                                                                listOf(importedConversationKey)
                                                            )
                                                            analyseRelationshipSuggestionsAfterImport(
                                                                context.applicationContext,
                                                                importedConversationKey,
                                                                localModelRuntime
                                                            )
                                                        }
                                                    }
                                                }
                                                screenshotChatImportStatus = if (saved.alreadyImported) {
                                                    "This screenshot conversation has already been imported."
                                                } else {
                                                    "Imported ${saved.insertedMessages} reviewed messages. Original screenshot bytes were not retained."
                                                }
                                                screenshotChatContacts = DatabaseAccess.scope.withAccess {
                                                    LocalDatabase.get(context).archiveDao().contacts()
                                                }
                                            }.onFailure {
                                                screenshotChatImportStatus = it.message ?: "Could not import this screenshot conversation."
                                            }
                                            screenshotChatImportBusy = false
                                        }
                                    },
                                    enabled = !screenshotChatImportBusy &&
                                        screenshotChatKind in setOf("one_to_one", "group") &&
                                        screenshotReviewedMessages.count { it.text.isNotBlank() } >= 2 &&
                                        screenshotReviewedMessages.none { it.side == app.socialos.intelligence.ScreenshotMessageSide.UNCERTAIN } &&
                                        (screenshotChatKind == "group" || screenshotSelectedContactId.isNotBlank() || screenshotNewPersonName.isNotBlank()),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(if (screenshotChatImportBusy) "Importing…" else "Confirm and import reviewed chat")
                                }
                            }
                        }
                        if (screenshotChatImportStatus.isNotBlank()) {
                            Text(screenshotChatImportStatus, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (section == "Chat" && pendingMedia.isNotEmpty()) item {
                ElevatedCard {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Matched media ready for local analysis", style = MaterialTheme.typography.titleMedium)
                        Text("PhoenixOS processes each selected file in temporary cache, saves only a short description or bounded text excerpt/transcript and source link, then deletes the temporary copy. Photos use bundled on-device image labelling; GIFs and supported videos are sampled at up to three representative frames; PDFs use on-device OCR and DOCX/text files use bounded local text extraction. Audio is prepared for offline transcription, but remains metadata-only until a compatible local speech model is installed. Videos longer than three minutes and unsupported formats remain metadata-only.", style = MaterialTheme.typography.bodySmall)
                        pendingMedia.take(20).forEach { attachment ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(attachment.fileName ?: "Unnamed attachment", style = MaterialTheme.typography.bodyMedium)
                                Text("Sender label: ${attachment.senderLabel} · ${attachment.mimeType}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Button(
                                    onClick = {
                                        scope.launch {
                                            mediaAnalysisBusyId = attachment.attachmentId
                                            mediaAnalysisStatus = "Analysing ${attachment.fileName ?: "attachment"} locally…"
                                            val result = withContext(Dispatchers.IO) {
                                                runCatchingCancellable {
                                                    val source = attachment.sourceUri ?: error("The selected ZIP is no longer available. Re-import it and choose the companion ZIP.")
                                                    val fileName = attachment.fileName ?: error("This attachment has no filename to match.")
                                                    val analysis = WhatsAppMediaZipImport.process(
                                                        context = context,
                                                        uri = Uri.parse(source),
                                                        requestedFileName = fileName,
                                                        cacheDirectory = context.cacheDir
                                                    ) { staged ->
                                                        when {
                                                            LocalAudioTranscriptionAnalyzer.supportsAudio(attachment.mimeType, fileName) ->
                                                                LocalAudioTranscriptionAnalyzer.analyse(staged, attachment.mimeType, fileName, LocalSpeechModelManager.selectedLanguage(context))
                                                            LocalDocumentTextExtractor.supportsDocument(attachment.mimeType, fileName) ->
                                                                LocalDocumentTextExtractor.analyse(staged, attachment.mimeType, fileName)
                                                            LocalMediaVideoAnalyzer.supportsVideo(attachment.mimeType) -> {
                                                                val video = LocalMediaVideoAnalyzer.analyse(staged, attachment.mimeType)
                                                                app.socialos.media.LocalMediaAnalysis(video.category, video.description, video.analyzerId)
                                                            }
                                                            else -> LocalMediaImageAnalyzer.analyse(staged, attachment.mimeType)
                                                        }
                                                    }
                                                    val now = System.currentTimeMillis()
                                                    DatabaseAccess.scope.withAccess {
                                                        val db = LocalDatabase.get(context)
                                                        db.withTransaction {
                                                        db.archiveDao().saveMediaObservation(
                                                            MediaObservation(
                                                                observationId = UUID.randomUUID().toString(),
                                                                attachmentId = attachment.attachmentId,
                                                                category = analysis.category,
                                                                description = analysis.description,
                                                                transcript = analysis.transcript,
                                                                analyzerId = analysis.analyzerId,
                                                                createdAt = now
                                                            )
                                                        )
                                                        db.archiveDao().updateAttachmentAnalysisState(
                                                            attachment.attachmentId,
                                                            if (analysis.category.endsWith("_metadata")) "metadata_only" else "analysed"
                                                        )
                                                        }
                                                    }
                                                    analysis
                                                }
                                            }
                                            result.onSuccess { analysis ->
                                                mediaAnalysisStatus = analysis.description
                                                mediaRefreshToken++
                                            }.onFailure { error ->
                                                DatabaseAccess.scope.withAccess {
                                                    LocalDatabase.get(context).archiveDao()
                                                        .updateAttachmentAnalysisState(attachment.attachmentId, "analysis_failed")
                                                }
                                                mediaAnalysisStatus = error.message ?: "Could not analyse this attachment."
                                                mediaRefreshToken++
                                            }
                                            mediaAnalysisBusyId = null
                                        }
                                    },
                                    enabled = mediaAnalysisBusyId == null,
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(if (mediaAnalysisBusyId == attachment.attachmentId) "Analysing…" else "Analyse locally") }
                            }
                            HorizontalDivider()
                        }
                        if (mediaAnalysisStatus.isNotBlank()) Text(mediaAnalysisStatus, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (section == "Chat" && preview != null) {
                val currentPreview = preview!!
                item {
                    ElevatedCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Confirm your identity in this chat", style = MaterialTheme.typography.titleMedium)
                            Text("Participants below were extracted from the selected export. Which name in this chat is you? PhoenixOS remembers your choice for future imports.")
                            if (currentPreview.matches.isNotEmpty()) {
                                Text("Possible existing conversation", style = MaterialTheme.typography.titleSmall)
                                Text("These chats may be the same conversation. Choose the one you recognise, or keep this one separate. Your earlier chats will not be replaced.")
                                Row(
                                    Modifier.fillMaxWidth().selectable(
                                        selected = selectedExistingConversationKey.isBlank(),
                                        onClick = { selectedExistingConversationKey = ""; selectedSelf = "" }
                                    ).padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = selectedExistingConversationKey.isBlank(), onClick = { selectedExistingConversationKey = ""; selectedSelf = "" })
                                    Text("Keep as a separate conversation")
                                }
                                currentPreview.matches.forEach { match ->
                                    val key = match.conversation.conversationKey
                                    Row(
                                        Modifier.fillMaxWidth().selectable(
                                            selected = selectedExistingConversationKey == key,
                                            onClick = {
                                                selectedExistingConversationKey = key
                                                selectedSelf = match.selfSender.orEmpty()
                                            }
                                        ).padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = selectedExistingConversationKey == key,
                                            onClick = {
                                                selectedExistingConversationKey = key
                                                selectedSelf = match.selfSender.orEmpty()
                                            }
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(match.conversation.displayLabel)
                                            Text("${match.sharedParticipants} people in common", style = MaterialTheme.typography.bodySmall)
                                            Text(if (match.selfSender != null) "Previously confirmed identity: ${match.selfSender}" else "Identity needs confirmation", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                                HorizontalDivider()
                            }
                            if (selectedExistingConversationKey.isNotBlank()) {
                                Text("Adding to the selected existing conversation.", style = MaterialTheme.typography.bodySmall)
                            }
                            currentPreview.participants
                                .filterNot { (sender, _) -> selectedSelf.isNotBlank() && sender == selectedSelf }
                                .forEach { (person, count) ->
                                Row(
                                    Modifier.fillMaxWidth()
                                        .selectable(selected = selectedSelf == person, onClick = { selectedSelf = person })
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = selectedSelf == person, onClick = { selectedSelf = person })
                                    Column(Modifier.weight(1f)) {
                                        Text(person, style = MaterialTheme.typography.bodyLarge)
                                        Text("$count messages", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            HorizontalDivider()
                            Text("Optional media files", style = MaterialTheme.typography.titleSmall)
                            Text("Choose the companion WhatsApp ZIP. PhoenixOS temporarily copies it to app cache for bounded inspection, then deletes that copy. Media entries are never permanently extracted or retained.", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(
                                onClick = { mediaZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                                enabled = !importing,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (mediaZipMatches.isEmpty()) "Choose matching media ZIP" else "Choose a different media ZIP") }
                            Text(mediaZipStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            HorizontalDivider()
                            if (currentPreview.savedIdentityName == null) {
                                Text("Set your identity once", style = MaterialTheme.typography.titleSmall)
                                OutlinedTextField(
                                    value = preferredName,
                                    onValueChange = { preferredName = it },
                                    label = { Text("Your preferred name") },
                                    placeholder = { Text("What should PhoenixOS call you?") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                Text("PhoenixOS will keep using your saved identity: ${currentPreview.savedIdentityName}.")
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        importing = true
                                        importStatus = "Adding this export to your encrypted archive…"
                                        val result = withContext(Dispatchers.IO) {
                                            runCatchingCancellable {
                                                saveWhatsAppImport(
                                                    context,
                                                    currentPreview,
                                                    selectedSelf,
                                                    preferredName.trim(),
                                                    selectedExistingConversationKey,
                                                    mediaZipUri?.toString(),
                                                    mediaZipMatches
                                                )
                                            }
                                        }
                                        result.onSuccess { saved ->
                                            // Re-import is idempotent: the persisted cursor resumes any
                                            // unfinished lexical/evidence indexing for this conversation.
                                            saved.conversationKey?.let { importedConversationKey ->
                                                scope.launch(Dispatchers.IO) {
                                                    runCatchingCancellable {
                                                        ConversationMemoryWorkQueue.enqueueAndDrain(
                                                            context.applicationContext,
                                                            listOf(importedConversationKey)
                                                        )
                                                        analyseRelationshipSuggestionsAfterImport(
                                                            context.applicationContext,
                                                            importedConversationKey,
                                                            localModelRuntime
                                                        )
                                                    }
                                                }
                                            }
                                            importedCount = saved.insertedMessages
                                            importStatus = when {
                                                saved.alreadyImported -> "This exact export is already in your archive. No duplicate import was created."
                                                saved.insertedMessages == 0 -> "Export recorded. All its messages were already present in the archive."
                                                else -> "Added ${saved.insertedMessages} new messages from “${currentPreview.label}”. Previous chats remain stored."
                                            }
                                            preview = null
                                            selectedSection = "Local AI"
                                            mediaZipUri = null
                                            mediaRefreshToken++
                                            mediaZipMatches = emptyMap()
                                            styleProfile = analyzeTrustedCommunicationStyle(context)
                                        }.onFailure { error ->
                                            importStatus = error.message ?: "Could not save this conversation."
                                        }
                                        importing = false
                                    }
                                },
                                enabled = !importing && selectedSelf.isNotBlank() &&
                                    (currentPreview.savedIdentityName != null || preferredName.isNotBlank()),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (importing) "Saving…" else "Confirm and add to archive") }
                            TextButton(onClick = { preview = null }) { Text("Cancel") }
                        }
                    }
                }
            }
            if (section == "Chat" && importedCount > 0) {
                item { Text("$importedCount new messages added to the archive.", style = MaterialTheme.typography.labelMedium) }
            }
            if (section == "Local AI") item {
                LocalAiHomeScreen(
                    localModelRuntime = localModelRuntime,
                    styleProfile = styleProfile,
                    onImportHistory = { selectedSection = "Chat" },
                    onNavigate = { destination -> selectedSection = destination },
                    initialContactId = requestedAiContactId,
                    onInitialContactConsumed = { requestedAiContactId = null }
                )
            }
            if (section == "Communication Profile") item {
                var communicationToolsExpanded by rememberSaveable { mutableStateOf(false) }
                AuroraGlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Communication style profile", style = MaterialTheme.typography.titleMedium)
                        val profile = styleProfile
                        if (profile == null || profile.messageCount == 0) {
                            Text("Import conversations and confirm your sender identity. PhoenixOS builds a baseline from your outgoing messages only.")
                        } else {
                            Text("Trusted baseline from ${profile.messageCount} messages you explicitly approved below. Unreviewed and rejected messages are excluded.")
                            Text(
                                CommunicationStyleAnalyzer.plainLanguageSummary(profile),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text("Average length: ${profile.averageWords} words · Short messages: ${profile.shortMessagePercent}%")
                            Text("Questions: ${profile.questionPercent}% · Exclamations: ${profile.exclamationPercent}%")
                            Text("Emoji use: ${profile.emojiMessagePercent}% · Lowercase starts: ${profile.lowercaseStartPercent}%")
                            Text("Greeting messages: ${profile.greetingPercent}%")
                        }
                        Text(
                            "These patterns describe only messages you approved. They are not personality labels and cannot identify who authored a message.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = { communicationToolsExpanded = !communicationToolsExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (communicationToolsExpanded) "Hide review tools" else "Review samples and tools")
                        }
                        AnimatedVisibility(
                            visible = communicationToolsExpanded,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HorizontalDivider()
                        Text("Review outgoing messages for your trusted baseline", style = MaterialTheme.typography.titleSmall)
                        Text("Only messages you approve become writing samples. Rejected and uncertain messages stay out of the baseline. Your decisions are saved in the encrypted local archive.", style = MaterialTheme.typography.bodySmall)
                        Text("${styleReviewDecisions.values.count { it == "approved" }} approved · ${styleReviewDecisions.values.count { it == "rejected" }} rejected · ${styleReviewDecisions.values.count { it == "uncertain" }} marked uncertain", style = MaterialTheme.typography.labelMedium)
                        if (styleReviewActionStatus.isNotBlank()) {
                            Text(styleReviewActionStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        if (styleReviewCandidates.isEmpty()) {
                            Text("No unreviewed outgoing messages in the current review batch. Import more conversation history to review additional samples.", style = MaterialTheme.typography.bodySmall)
                        } else {
                            styleReviewCandidates.take(20).forEach { message ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(message.body.take(220), style = MaterialTheme.typography.bodyMedium)
                                        Text("From ${styleScanConversations.firstOrNull { it.conversationKey == message.conversationKey }?.displayLabel ?: "an archived conversation"} · ${java.text.DateFormat.getDateInstance().format(java.util.Date(message.receivedAt))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            TextButton(
                                                enabled = message.id !in styleReviewSavingIds,
                                                onClick = { changeStyleReviewDecision(message, "approved") }
                                            ) { Text("Approve") }
                                            TextButton(
                                                enabled = message.id !in styleReviewSavingIds,
                                                onClick = { changeStyleReviewDecision(message, "rejected") }
                                            ) { Text("Reject") }
                                            TextButton(
                                                enabled = message.id !in styleReviewSavingIds,
                                                onClick = { changeStyleReviewDecision(message, "uncertain") }
                                            ) { Text("Uncertain") }
                                        }
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                            if (styleReviewHasMore) {
                                OutlinedButton(onClick = {
                                    scope.launch {
                                        styleReviewLoadingMore = true
                                        styleReviewLoadStatus = ""
                                        try {
                                            val page = DatabaseAccess.scope.withAccess {
                                                LocalDatabase.get(context).messageDao()
                                                    .unreviewedOutgoingStyleReviewPageAfter(styleReviewCursorAt, styleReviewCursorId)
                                            }
                                            val visible = page.take(20)
                                            styleReviewCandidates = (styleReviewCandidates + visible).distinctBy { it.id }
                                            visible.lastOrNull()?.let {
                                                styleReviewCursorAt = it.receivedAt
                                                styleReviewCursorId = it.id
                                            }
                                            styleReviewHasMore = page.size > 20
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            styleReviewLoadStatus = "Could not load the next review page. Please try again."
                                        } finally {
                                            styleReviewLoadingMore = false
                                        }
                                    }
                                }, enabled = !styleReviewLoadingMore, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (styleReviewLoadingMore) "Loading…" else "Load next 20 messages")
                                }
                                if (styleReviewLoadStatus.isNotBlank()) {
                                    Text(styleReviewLoadStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        if (styleReviewRecent.isNotEmpty()) {
                            HorizontalDivider()
                            Text("Recently reviewed samples", style = MaterialTheme.typography.titleSmall)
                            styleReviewRecent.take(10).forEach { message ->
                                val decision = styleReviewDecisions[message.id] ?: "uncertain"
                                Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                                    Text(message.body.take(180), style = MaterialTheme.typography.bodySmall)
                                    Text("Current decision: $decision", style = MaterialTheme.typography.labelSmall)
                                    Row(Modifier.fillMaxWidth()) {
                                        listOf("approved" to "Approve", "rejected" to "Reject", "uncertain" to "Uncertain").forEach { (value, label) ->
                                            TextButton(
                                                enabled = message.id !in styleReviewSavingIds,
                                                onClick = { changeStyleReviewDecision(message, value) }
                                            ) { Text(label) }
                                        }
                                        TextButton(
                                            enabled = message.id !in styleReviewSavingIds,
                                            onClick = { changeStyleReviewDecision(message, null) }
                                        ) { Text("Undo") }
                                    }
                                }
                            }
                        }
                        HorizontalDivider()
                        Text("Check a conversation for writing-style differences", style = MaterialTheme.typography.titleSmall)
                        Text("Choose a conversation. PhoenixOS compares it only against messages you have approved from other conversations. Suspect, rejected, incoming and unreviewed messages are excluded.", style = MaterialTheme.typography.bodySmall)
                        Box {
                            TextButton(onClick = { styleScanMenuExpanded = true }, enabled = styleScanConversations.isNotEmpty()) {
                                Text(styleScanConversations.firstOrNull { it.conversationKey == selectedStyleScanKey }?.displayLabel ?: "Choose conversation")
                            }
                            DropdownMenu(expanded = styleScanMenuExpanded, onDismissRequest = { styleScanMenuExpanded = false }) {
                                styleScanConversations.forEach { conversation ->
                                    DropdownMenuItem(
                                        text = { Text(conversation.displayLabel) },
                                        onClick = {
                                            selectedStyleScanKey = conversation.conversationKey
                                            styleDeviation = null
                                            styleScanStatus = ""
                                            styleScanMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = {
                                val conversationKeyToCheck = selectedStyleScanKey
                                scope.launch {
                                    styleScanning = true
                                    styleDeviation = null
                                    styleScanStatus = "Comparing message patterns locally…"
                                    val result = runCatchingCancellable {
                                        val inputs = DatabaseAccess.scope.withAccess {
                                            val dao = LocalDatabase.get(context).messageDao()
                                            dao.trustedOutgoingForStyleAnalysisExcluding(conversationKeyToCheck) to
                                                dao.outgoingMessagesForStyleCheck(conversationKeyToCheck)
                                        }
                                        withContext(Dispatchers.Default) {
                                            WritingStyleDeviationAnalyzer.compare(inputs.first, inputs.second)
                                        }
                                    }
                                    result.onSuccess { deviation ->
                                        styleDeviation = deviation
                                        styleScanStatus = when {
                                            deviation == null -> "Not enough data. PhoenixOS needs at least 30 baseline messages and 8 messages in the selected conversation."
                                            deviation.needsReview -> "This batch differs from the baseline enough to review. It does not prove someone else wrote these messages."
                                            else -> "No strong writing-style difference was detected in this batch."
                                        }
                                    }.onFailure { styleScanStatus = it.message ?: "Could not compare writing styles." }
                                    styleScanning = false
                                }
                            },
                            enabled = selectedStyleScanKey.isNotBlank() && !styleScanning,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (styleScanning) "Checking…" else "Check selected conversation") }
                        HorizontalDivider()
                        Text("Check a screenshot", style = MaterialTheme.typography.titleSmall)
                        Text("OCR runs on this device. Screenshots can contain both sides of a chat, so edit the extracted text and leave only messages you wrote. Each non-empty line is treated as one message.", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(
                            onClick = { screenshotLauncher.launch(arrayOf("image/*")) },
                            enabled = !screenshotOcrBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (screenshotOcrBusy) "Reading screenshot…" else "Choose screenshot pages") }
                        if (screenshotOcrStatus.isNotBlank()) Text(screenshotOcrStatus, style = MaterialTheme.typography.bodySmall)
                        screenshotChatParse?.let { parsed ->
                            if (parsed.messages.isNotEmpty()) {
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Chat structure preview", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Header candidate: ${parsed.headerCandidate ?: "Not identified"} · ${parsed.messages.size} message rows · ${(parsed.confidence * 100).toInt()}% layout confidence",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Text(
                                            "Incoming-side: ${parsed.incomingCount} · Outgoing-side: ${parsed.outgoingCount} · Uncertain: ${parsed.uncertainCount}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        parsed.messages.take(12).forEach { message ->
                                            val side = when (message.side) {
                                                app.socialos.intelligence.ScreenshotMessageSide.INCOMING -> "Incoming side"
                                                app.socialos.intelligence.ScreenshotMessageSide.OUTGOING -> "Outgoing side"
                                                app.socialos.intelligence.ScreenshotMessageSide.UNCERTAIN -> "Uncertain side"
                                            }
                                            Text("$side · ${message.text}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        if (parsed.messages.size > 12) {
                                            Text("${parsed.messages.size - 12} more rows detected.", style = MaterialTheme.typography.bodySmall)
                                        }
                                        parsed.warnings.forEach { warning ->
                                            Text("• $warning", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                        if (screenshotOcrText.isNotBlank()) {
                            OutlinedTextField(
                                value = screenshotOcrText,
                                onValueChange = { screenshotOcrText = it },
                                label = { Text("Edit to keep only your messages") },
                                minLines = 4,
                                maxLines = 8,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "${screenshotOcrText.lineSequence().count { it.isNotBlank() }} messages detected · 8 minimum · 2,000 maximum",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    val screenshotSampleText = screenshotOcrText
                                    scope.launch {
                                        styleScanning = true
                                        val result = runCatchingCancellable {
                                            val baseline = DatabaseAccess.scope.withAccess {
                                                LocalDatabase.get(context).messageDao().trustedOutgoingForStyleAnalysis()
                                            }
                                            val sample = WritingStyleSampleParser.parseLines(
                                                screenshotSampleText,
                                                sourceLabel = "Screenshot OCR"
                                            )
                                            withContext(Dispatchers.Default) {
                                                WritingStyleDeviationAnalyzer.compare(baseline, sample)
                                            }
                                        }
                                        result.onSuccess { deviation ->
                                            styleDeviation = deviation
                                            styleScanStatus = when {
                                                deviation == null -> "Not enough data. At least 30 baseline messages and 8 selected lines are required."
                                                deviation.needsReview -> "This screenshot sample differs from your baseline enough to review. This is not proof of another author."
                                                else -> "No strong writing-style difference was detected in the selected screenshot text."
                                            }
                                        }.onFailure { styleScanStatus = it.message ?: "Could not compare screenshot text." }
                                        styleScanning = false
                                    }
                                },
                                enabled = !styleScanning && screenshotOcrText.lineSequence().count { it.isNotBlank() } in 8..WritingStyleSampleParser.MAX_SAMPLE_MESSAGES,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (styleScanning) "Checking…" else "Compare selected messages with my style") }
                        }
                        HorizontalDivider()
                        Text("Paste a text sample", style = MaterialTheme.typography.titleSmall)
                        Text("For exports that are not supported yet, paste only messages you wrote. Put one message on each line; blank lines are ignored. The comparison uses only messages you explicitly approved as your own writing. This text is compared locally and is not imported into your archive.", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            value = manualStyleSampleText,
                            onValueChange = { manualStyleSampleText = it },
                            label = { Text("Your messages, one per line") },
                            minLines = 4,
                            maxLines = 8,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "${manualStyleSampleText.lineSequence().count { it.isNotBlank() }} messages detected · 8 minimum · 2,000 maximum",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                val pastedText = manualStyleSampleText
                                scope.launch {
                                    styleScanning = true
                                    styleDeviation = null
                                    styleScanStatus = "Comparing pasted messages locally…"
                                    val result = runCatchingCancellable {
                                        val baseline = DatabaseAccess.scope.withAccess {
                                            LocalDatabase.get(context).messageDao().trustedOutgoingForStyleAnalysis()
                                        }
                                        val sample = WritingStyleSampleParser.parseLines(pastedText)
                                        withContext(Dispatchers.Default) {
                                            WritingStyleDeviationAnalyzer.compare(baseline, sample)
                                        }
                                    }
                                    result.onSuccess { deviation ->
                                        styleDeviation = deviation
                                        styleScanStatus = when {
                                            deviation == null -> "Not enough data. At least 30 approved baseline messages and 8 non-empty sample lines are required."
                                            deviation.needsReview -> "This pasted sample differs from your baseline enough to review. This is not proof of another author."
                                            else -> "No strong writing-style difference was detected in the pasted sample."
                                        }
                                    }.onFailure { styleScanStatus = it.message ?: "Could not compare pasted messages." }
                                    styleScanning = false
                                }
                            },
                            enabled = !styleScanning && manualStyleSampleText.lineSequence().count { it.isNotBlank() } in 8..WritingStyleSampleParser.MAX_SAMPLE_MESSAGES,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (styleScanning) "Checking…" else "Compare pasted messages") }
                        TextButton(
                            onClick = {
                                manualStyleSampleText = ""
                                styleDeviation = null
                                styleScanStatus = ""
                            },
                            enabled = manualStyleSampleText.isNotBlank() && !styleScanning
                        ) { Text("Clear pasted sample") }
                        if (styleScanStatus.isNotBlank()) Text(styleScanStatus, style = MaterialTheme.typography.bodySmall)
                        styleDeviation?.let { result ->
                            Text("Heuristic style-difference index: ${result.differenceScore}/100 · Review cue: ${WritingStyleDeviationAnalyzer.REVIEW_THRESHOLD}", style = MaterialTheme.typography.titleSmall)
                            Text("This index averages normalized writing-style differences. It is a review aid, not a calibrated identity score or author probability.", style = MaterialTheme.typography.bodySmall)
                            Text("Compared ${result.sampleMessageCount} messages against ${result.baselineMessageCount} baseline messages.", style = MaterialTheme.typography.bodySmall)
                            if (result.featureDifferences.isNotEmpty()) {
                                Text("Style signals", style = MaterialTheme.typography.labelLarge)
                                result.featureDifferences.forEach { difference ->
                                    Text(
                                        difference.feature + ": " + difference.baselineValue + " → " +
                                            difference.sampleValue + " · " + difference.differencePoints +
                                            (if (difference.differenceKind == "percentage points") " percentage-point gap" else "% relative difference"),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            Text(
                                "Evidence volume: " + result.evidenceVolume +
                                    ". This describes sample size, not the likelihood of a particular author.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (result.exampleMessages.isNotEmpty()) {
                                Text("Example messages in the checked sample", style = MaterialTheme.typography.labelLarge)
                                result.exampleMessages.forEach { excerpt -> Text("“${excerpt}”", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                            Text("Treat this as a prompt to inspect the messages. A different topic, mood, language, device, or context can change writing style; PhoenixOS cannot identify the actual author with certainty.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                            }
                        }
                    }
                }
            }
            if (section == "Chat") item { ConversationArchiveCard() }
            if (section == "People") item { VCardImportCard() }
            if (section == "People") item { TelegramContactsImportCard() }
            if (section == "People") item {
                ContactsManagerCard(
                    localModelRuntime = localModelRuntime,
                    initialContactId = requestedProfileId,
                    onProfileOpened = { requestedProfileId = null },
                    onOpenLocalAiForPerson = { contactId ->
                        requestedAiContactId = contactId
                        selectedSection = "Local AI"
                    },
                    onOpenRelationshipMapForPerson = { contactId ->
                        requestedMapContactId = contactId
                        selectedSection = "Relationship Map"
                    }
                )
            }
            if (section == "Relationship Map") item {
                RelationshipMapCard(
                    onOpenPerson = { contactId -> requestedProfileId = contactId; selectedSection = "People" },
                    initialContactId = requestedMapContactId,
                    onInitialContactConsumed = { requestedMapContactId = null }
                )
            }
            if (section == "Settings") item {
                LocalModelSettingsCard(localModelRuntime)
            }
            if (section == "Settings") item {
                StorageMaintenanceCard(localModelRuntime)
            }
            if (section == "Settings") item {
                DatabaseWipeCard(onWiped = { selectedSection = "Local AI" })
            }
            if (section == "Settings") item {
                PersonContextSettingsCard()
            }
            if (section == "Settings") item {
                AuroraGlassSurface(
                    modifier = Modifier.fillMaxWidth().animateContentSize(),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Appearance", style = MaterialTheme.typography.titleMedium)
                        Text("Choose how PhoenixOS should look.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("CURRENT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(
                                    when (appearanceMode) {
                                        "light" -> "Light"
                                        "system" -> "Following device settings"
                                        else -> "Dark"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        listOf("system" to "Follow device", "dark" to "Dark (default)", "light" to "Light").forEach { (value, label) ->
                            Row(
                                Modifier.fillMaxWidth().selectable(
                                    selected = appearanceMode == value,
                                    onClick = { appearanceMode = value }
                                ).padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = appearanceMode == value, onClick = { appearanceMode = value })
                                Text(label)
                            }
                        }
                    }
                }
            }
            if (section == "Settings") item {
                AuroraGlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Offline speech transcription", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Import a ZIP containing the extracted multilingual Whisper Tiny int8 files (about 100 MB) from on-device storage. It must contain tiny-encoder.int8.onnx, tiny-decoder.int8.onnx and tiny-tokens.txt. PhoenixOS does not download the model. Audio stays metadata-only until you enable transcription.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Local model")
                                Text(if (speechModelInstalled) "Whisper Tiny · multilingual · int8" else "Not installed", style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(
                                enabled = !speechModelBusy,
                                onClick = {
                                    speechModelLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                                }
                            ) { Text(if (speechModelInstalled) "Replace" else "Import ZIP") }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Enable transcription")
                                Text("Runs locally on the phone using CPU inference.", style = MaterialTheme.typography.bodySmall)
                            }
                            Switch(
                                checked = speechTranscriptionEnabled,
                                enabled = speechModelInstalled && !speechModelBusy,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        speechModelBusy = true
                                        val result = runCatchingCancellable {
                                            LocalSpeechModelManager.setTranscriptionEnabled(context, enabled)
                                        }
                                        if (result.isSuccess) {
                                            speechTranscriptionEnabled = result.getOrDefault(false)
                                            speechModelStatus = if (speechTranscriptionEnabled) {
                                                "Offline speech transcription is enabled."
                                            } else {
                                                "Offline speech transcription is off. Audio remains metadata-only."
                                            }
                                        } else {
                                            speechModelStatus = result.exceptionOrNull()?.message
                                                ?: "Could not change the transcription setting."
                                        }
                                        speechModelBusy = false
                                    }
                                }
                            )
                        }
                        if (speechModelInstalled) {
                            Text("Speech recognition: automatic multilingual detection", style = MaterialTheme.typography.bodySmall)
                            Text("Understands English, Hindi and Hinglish, including mixed sentences. Transcripts preserve the recognised speech; AI replies remain English-only.")
                            TextButton(
                                enabled = !speechModelBusy,
                                onClick = {
                                    scope.launch {
                                        speechModelBusy = true
                                        val result = runCatchingCancellable { LocalSpeechModelManager.removeModel(context) }
                                        if (result.isSuccess) {
                                            speechModelInstalled = false
                                            speechTranscriptionEnabled = false
                                            speechModelStatus = "Local speech model removed. Audio remains metadata-only."
                                        } else {
                                            speechModelStatus = result.exceptionOrNull()?.message ?: "Could not remove the model."
                                        }
                                        speechModelBusy = false
                                    }
                                }
                            ) { Text("Remove local model") }
                        }
                        Text(speechModelStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (section == "Settings") item { Text("Platform connectors", style = MaterialTheme.typography.titleLarge) }
            if (section == "Settings") items(ConnectorRegistry.connectors) { connector ->
                AuroraGlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                            "History: ${if (connector.capabilities.readHistory) "available" else "not available"} · " +
                                "Live updates: ${if (connector.capabilities.receiveLiveUpdates) "available" else "not available"} · " +
                                "Attachments: ${if (connector.capabilities.supportsAttachments) "supported import path" else "not available"} · " +
                                "Send: ${if (connector.capabilities.sendMessages) "enabled" else "not enabled"}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
            if (section == "Settings") item {
                Text("Connector status describes the integration contract, not a claim that every platform connection is already implemented.", style = MaterialTheme.typography.bodySmall)
            }
        }
        }
    }
    }
    }
}

private fun readWhatsAppExport(context: Context, uri: Uri): ImportPreview {
    val displayName = context.contentResolver.query(
        uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
    )?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "WhatsApp chat"

    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val limit = 15 * 1024 * 1024
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= limit) { "This export is larger than the 15 MB import limit." }
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    } ?: error("PhoenixOS could not open the selected file.")

    val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
    val parsed = WhatsAppExportParser.parse(text)
    require(parsed.isNotEmpty()) {
        "PhoenixOS couldn't recognise the timestamps or message format in this export. No messages were saved. If it happens again, share the exported .txt here so I can match its exact format."
    }
    val label = displayName.removeSuffix(".txt").ifBlank { "WhatsApp chat" }
    val participants = parsed.map { it.sender }.distinct().sorted().joinToString("|")
    val conversationKey = "whatsapp:${sha256("$label|$participants")}"
    val contentHash = sha256(text)
    return ImportPreview(label, parsed, conversationKey, contentHash)
}

private suspend fun saveScreenshotChatImport(
    context: Context,
    title: String,
    chatKind: String,
    reviewedMessages: List<ScreenshotReviewedMessage>,
    selectedContactId: String,
    newPersonName: String
): ImportSaveResult {
    require(chatKind == "one_to_one" || chatKind == "group") { "Confirm whether this is a one-to-one or group conversation." }
    return DatabaseAccess.scope.withAccess {
        val db = LocalDatabase.get(context)
    val archive = db.archiveDao()
    val now = System.currentTimeMillis()
    val conversationTitle = title.trim().ifBlank { "Screenshot conversation" }.take(80)
    val contact = if (chatKind == "one_to_one") {
        val selected = if (selectedContactId.isNotBlank()) {
            archive.contacts().firstOrNull { it.contactId == selectedContactId }
        } else null
        selected ?: run {
            require(newPersonName.isNotBlank()) { "Select an existing person or enter a name for a new People profile." }
            null
        }
    } else null
    val incomingLabel = when {
        chatKind == "group" -> "Unassigned participant"
        contact != null -> contact.displayName
        else -> newPersonName.trim().take(80)
    }
    val messages = ScreenshotChatImportMapper.map(reviewedMessages, chatKind, incomingLabel)
    val stableBody = messages.joinToString("\n") { "${it.senderLabel}:${it.body}" }
    val contentHash = sha256("screenshot|$conversationTitle|$chatKind|$stableBody")
    val conversationKey = "screenshot:${sha256(contentHash).take(32)}"
    val importId = UUID.randomUUID().toString()

        db.withTransaction {
        if (archive.hasImport(contentHash) > 0) return@withTransaction ImportSaveResult(0, true, conversationKey)
        val linkedContact = if (chatKind == "one_to_one" && contact == null) {
            val created = ContactIdentity(
                contactId = UUID.randomUUID().toString(),
                displayName = incomingLabel,
                createdAt = now,
                updatedAt = now
            )
            archive.createContact(created)
            created
        } else contact

        val importRow = archive.insertImport(
            SourceImport(
                importId = importId,
                platform = "Screenshot",
                conversationKey = conversationKey,
                sourceLabel = conversationTitle,
                contentHash = contentHash,
                importedAt = now,
                messageCount = messages.size
            )
        )
        if (importRow == -1L) return@withTransaction ImportSaveResult(0, true, conversationKey)

        archive.upsertConversation(conversationKey, "Screenshot", conversationTitle, now, now)
        val participantCounts = messages.groupingBy {
            it.senderLabel
        }.eachCount()
        archive.upsertParticipants(participantCounts.map { (sender, count) ->
            ConversationParticipant(conversationKey, sender, count)
        })
        archive.saveAliases(participantCounts.keys.map { sender ->
            ParticipantAlias(conversationKey, sender, sender == "You", now)
        })

        var insertedCount = 0
        val occurrenceTracker = MessageOccurrenceTracker()
        messages.forEachIndexed { index, message ->
            val outgoing = message.isOutgoing
            val sender = message.senderLabel
            val receivedAt = now + index
            val occurrenceIndex = occurrenceTracker.next(conversationKey, receivedAt, sender, message.body)
            val row = SocialMessage(
                platform = "Screenshot",
                sender = sender,
                body = message.body,
                receivedAt = receivedAt,
                conversationKey = conversationKey,
                isOutgoing = outgoing,
                occurrenceIndex = occurrenceIndex
            )
            val inserted = db.messageDao().insert(row)
            val messageId = if (inserted == -1L) {
                db.messageDao().findId(conversationKey, receivedAt, sender, message.body, occurrenceIndex)
            } else {
                insertedCount++
                inserted
            }
            if (messageId != null) archive.linkMessageSource(MessageSource(messageId, importId))
        }
        if (chatKind == "one_to_one" && linkedContact != null) {
            archive.confirmParticipantContactLink(
                ParticipantContactLink(
                    conversationKey = conversationKey,
                    senderLabel = incomingLabel,
                    contactId = linkedContact.contactId,
                    linkedAt = now,
                    confirmation = "user_confirmed_screenshot_import"
                )
            )
        }
        ImportSaveResult(insertedCount, false, conversationKey)
        }
    }
}

private suspend fun saveWhatsAppImport(
    context: Context,
    preview: ImportPreview,
    selectedSelf: String,
    preferredName: String,
    selectedConversationKey: String,
    mediaZipUri: String?,
    mediaZipMatches: Map<String, MediaZipMatch>
): ImportSaveResult {
    require(selectedSelf.isNotBlank()) { "Select which participant is you." }
    require(preview.participants.any { it.first == selectedSelf }) { "The selected identity is not in this export." }

    return DatabaseAccess.scope.withAccess {
        val db = LocalDatabase.get(context)
    val archive = db.archiveDao()
    val now = System.currentTimeMillis()
    val importId = UUID.randomUUID().toString()
    val conversationKey = selectedConversationKey.ifBlank { preview.conversationKey }
    val contentHash = sha256("$conversationKey|${preview.contentHash}")
        db.withTransaction {
        val identity = archive.identity()
        if (identity == null) {
            require(preferredName.isNotBlank()) { "Enter the name PhoenixOS should use for you." }
            archive.saveIdentity(UserIdentity(preferredName = preferredName, createdAt = now, updatedAt = now))
        }

        val importRow = archive.insertImport(
            SourceImport(
                importId = importId,
                platform = "WhatsApp",
                conversationKey = conversationKey,
                sourceLabel = preview.label,
                contentHash = contentHash,
                importedAt = now,
                messageCount = preview.messages.size
            )
        )
        if (importRow == -1L) return@withTransaction ImportSaveResult(0, true, conversationKey)

        archive.upsertConversation(
            conversationKey = conversationKey,
            platform = "WhatsApp",
            displayLabel = preview.label,
            firstImportedAt = now,
            lastImportedAt = now
        )

        archive.saveAliases(
            preview.participants.map { (sender, _) ->
                ParticipantAlias(
                    conversationKey = conversationKey,
                    senderLabel = sender,
                    isSelf = sender == selectedSelf,
                    confirmedAt = now
                )
            }
        )

        // Automatically create/reuse People identities for every non-self sender.
        // Existing identities are reused only on an exact normalized name match;
        // ambiguous duplicate names are deliberately left unlinked rather than guessed.
        val knownContacts = archive.contacts()
        preview.participants.map { it.first }.filterNot { it == selectedSelf }.forEach { senderLabel ->
            val exactMatches = knownContacts.filter {
                normalizeParticipantLabel(it.displayName) == normalizeParticipantLabel(senderLabel)
            }
            val person = when (exactMatches.size) {
                1 -> exactMatches.single()
                0 -> ContactIdentity(
                    contactId = UUID.randomUUID().toString(),
                    displayName = senderLabel.trim().take(80),
                    createdAt = now,
                    updatedAt = now
                ).also {
                    archive.createContact(it)
                }
                else -> null
            }
            if (person != null) {
                archive.confirmParticipantContactLink(
                    ParticipantContactLink(
                        conversationKey = conversationKey,
                        senderLabel = senderLabel,
                        contactId = person.contactId,
                        linkedAt = now,
                        confirmation = "automatic_exact_sender_name_match"
                    )
                )
            }
        }

        var newlyInserted = 0
        val messageDao = db.messageDao()
        // A one-to-one claim set prevents two same-minute, same-sender messages with
        // identical captions but different filenames from collapsing into one row.
        val claimedReconciliationMessageIds = mutableSetOf<Long>()
        val occurrenceTracker = MessageOccurrenceTracker()
        preview.messages.forEach { message ->
            val occurrenceIndex = occurrenceTracker.next(
                conversationKey, message.timestampMillis, message.sender, message.body
            )
            val row = SocialMessage(
                platform = "WhatsApp",
                sender = message.sender,
                body = message.body,
                receivedAt = message.timestampMillis,
                conversationKey = conversationKey,
                isOutgoing = message.sender == selectedSelf,
                occurrenceIndex = occurrenceIndex
            )
            val stableBody = WhatsAppExportParser.stableMessageBodyForReconciliation(message.body)
            val existingReconciliationCandidate = messageDao.messagesAtTimestampBySender(
                conversationKey, message.timestampMillis, message.sender
            ).asSequence()
                .filter { it.id !in claimedReconciliationMessageIds }
                .filter { existing ->
                    WhatsAppExportParser.stableMessageBodyForReconciliation(existing.body) == stableBody
                }
                .minByOrNull { it.id }
            // Existing message bodies stay immutable so previously built local indexes remain valid.
            val insertedId = if (existingReconciliationCandidate != null) -1L else messageDao.insert(row)
            val messageId = when {
                existingReconciliationCandidate != null -> existingReconciliationCandidate.id
                insertedId == -1L -> messageDao.findId(conversationKey, message.timestampMillis, message.sender, message.body, occurrenceIndex)
                else -> {
                    newlyInserted++
                    insertedId
                }
            }
            messageId?.let(claimedReconciliationMessageIds::add)
            if (messageId != null) {
                archive.linkMessageSource(MessageSource(messageId, importId))
                val previousAttachments = archive.attachmentsForMessage(messageId)
                val previousAttachmentsByName = previousAttachments.mapNotNull { attachment ->
                    attachment.fileName?.let { it to attachment }
                }.toMap()
                val currentAttachmentNames = message.attachmentFileNames.toSet()
                previousAttachments
                    .filter { it.fileName == null || it.fileName !in currentAttachmentNames }
                    .forEach { stale ->
                        // Remove only obsolete filename pointers; unchanged media keeps its completed analysis.
                        archive.deleteArchivedAttachment(stale.attachmentId)
                    }
                message.attachmentFileNames.forEach { fileName ->
                    val extension = fileName.substringAfterLast('.', "").lowercase()
                    val mimeType = when (extension) {
                        "jpg", "jpeg" -> "image/jpeg"
                        "png" -> "image/png"
                        "webp" -> "image/webp"
                        "gif" -> "image/gif"
                        "mp4", "m4v" -> "video/mp4"
                        "mov" -> "video/quicktime"
                        "3gp" -> "video/3gpp"
                        "m4a" -> "audio/mp4"
                        "mp3" -> "audio/mpeg"
                        "opus" -> "audio/ogg"
                        "pdf" -> "application/pdf"
                        "doc" -> "application/msword"
                        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                        "xls" -> "application/vnd.ms-excel"
                        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                        "txt" -> "text/plain"
                        "csv" -> "text/csv"
                        "md" -> "text/markdown"
                        "json" -> "application/json"
                        else -> "application/octet-stream"
                    }
                    val existingAttachment = previousAttachmentsByName[fileName]
                    val zipMatch = mediaZipMatches[fileName]
                    val selectedZipHasMatch = mediaZipUri != null && zipMatch != null
                    archive.saveArchivedAttachment(
                        ArchivedAttachment(
                            attachmentId = sha256("$messageId|$fileName"),
                            messageId = messageId,
                            conversationKey = conversationKey,
                            senderLabel = message.sender,
                            platform = "WhatsApp",
                            mimeType = mimeType,
                            fileName = fileName,
                            sizeBytes = null,
                            durationMillis = null,
                            width = null,
                            height = null,
                            sourceUri = if (zipMatch is MediaZipMatch.Available && mediaZipUri != null) mediaZipUri else existingAttachment?.sourceUri,
                            analysisState = if (existingAttachment != null && !selectedZipHasMatch) existingAttachment.analysisState else when (zipMatch) {
                                is MediaZipMatch.Available -> if (mediaZipUri != null) "matched_zip_pending" else "matched_zip_access_not_persisted"
                                MediaZipMatch.Ambiguous -> "ambiguous_zip_match"
                                is MediaZipMatch.Rejected -> "rejected_zip_entry"
                                MediaZipMatch.Missing -> "missing_from_zip"
                                null -> "awaiting_media_file"
                            },
                            createdAt = message.timestampMillis
                        )
                    )
                }
            }
        }

        archive.upsertParticipants(
            messageDao.senderCounts(conversationKey).map { count ->
                ConversationParticipant(
                    conversationKey = conversationKey,
                    senderLabel = count.senderLabel,
                    messageCount = count.messageCount
                )
            }
        )
        // Recompute from the complete deduplicated archive, not from this export's arrival time.
        archive.refreshConversationMessageBounds(conversationKey)
        ImportSaveResult(newlyInserted, false, conversationKey)
    }
        }
    }

private data class StyleReviewMutationResult(
    val recent: List<SocialMessage>,
    val trustedMessages: List<SocialMessage>,
    val unreviewedPage: List<SocialMessage>? = null
)

private suspend fun persistStyleReviewDecision(
    context: Context,
    messageId: Long,
    decision: String?
): StyleReviewMutationResult = DatabaseAccess.scope.withAccess {
    val dao = LocalDatabase.get(context).messageDao()
    val trustedMessages = dao.updateWritingStyleReviewAndLoadTrustedBaseline(
        messageId, decision, System.currentTimeMillis()
    )
    StyleReviewMutationResult(
        recent = dao.recentlyReviewedOutgoingForStyleReview(),
        trustedMessages = trustedMessages,
        unreviewedPage = if (decision == null) dao.firstUnreviewedOutgoingStyleReviewPage() else null
    )
}

private data class CommunicationProfileLoadData(
    val conversations: List<ArchivedConversation>,
    val styleMessages: List<SocialMessage>,
    val firstPage: List<SocialMessage>,
    val recent: List<SocialMessage>,
    val decisions: Map<Long, String>
)

private suspend fun analyzeTrustedCommunicationStyle(context: Context): CommunicationStyleProfile {
    val (messages, savedSnapshot) = DatabaseAccess.scope.withAccess {
        val database = LocalDatabase.get(context)
        database.openHelper.writableDatabase
        val dao = database.messageDao()
        dao.trustedOutgoingForStyleAnalysis() to dao.writingStyleProfileSnapshot()
    }
    if (WritingStyleProfileSnapshotStore.isCurrent(savedSnapshot, messages)) {
        return WritingStyleProfileSnapshotStore.toProfile(savedSnapshot!!)
    }
    val profile = withContext(Dispatchers.Default) {
        CommunicationStyleAnalyzer.analyze(messages)
    }
    persistWritingStyleProfileSnapshot(context, messages, profile)
    return profile
}

private suspend fun persistWritingStyleProfileSnapshot(
    context: Context,
    approvedMessages: List<SocialMessage>,
    profile: CommunicationStyleProfile
): Boolean {
    val snapshot = WritingStyleProfileSnapshotStore.create(profile, approvedMessages, System.currentTimeMillis())
    return runCatching {
        DatabaseAccess.scope.withAccess {
            LocalDatabase.get(context).messageDao().saveWritingStyleProfileSnapshot(snapshot)
        }
    }.isSuccess
}

private fun normalizeParticipantLabel(value: String): String =
    java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFKC)
        .lowercase(java.util.Locale.ROOT)
        .replace(Regex("[\\u200B-\\u200F\\uFEFF]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

private fun sha256(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { byte -> "%02x".format(byte) }
}
