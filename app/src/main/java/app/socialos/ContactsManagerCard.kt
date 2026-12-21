package app.socialos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import app.socialos.data.ContactIdentity
import app.socialos.data.ContactSourceImport
import app.socialos.data.ParticipantCandidate
import app.socialos.data.ParticipantContactLink
import app.socialos.data.RelationshipLink
import app.socialos.data.RelationshipSuggestionWithPeople
import app.socialos.data.PersonInsight
import app.socialos.data.PersonInsightEvidence
import app.socialos.data.PendingPersonInsightUpdate
import app.socialos.data.PendingPersonInsightUpdateEvidence
import app.socialos.data.PersonInsightHistory
import app.socialos.data.PersonInsightReviewPolicy
import app.socialos.data.SocialMessage
import app.socialos.data.InsightHistoryMessagePreview
import app.socialos.intelligence.LocalPersonInsightAnalyzer
import app.socialos.intelligence.PersonInsightAnalysisWorkQueue
import app.socialos.intelligence.personMemorySampleIndices
import app.socialos.intelligence.suggestParticipantIdentityGroups
import app.socialos.intelligence.LocalModelPromptBuilder
import app.socialos.intelligence.LocalModelRuntimeAdapter
import app.socialos.intelligence.CommunicationPatternAnalyzer
import app.socialos.intelligence.CommunicationPatternSummary
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

internal const val PROFILE_MESSAGE_PAGE_SIZE = 20
internal const val PROFILE_IMPORT_SOURCE_PAGE_SIZE = 50
internal const val PROFILE_MESSAGE_SEARCH_LIMIT = 100

internal fun splitContactMessageSearchPage(
    rows: List<app.socialos.data.ContactMessagePreview>,
    pageSize: Int = PROFILE_MESSAGE_SEARCH_LIMIT
): Pair<List<app.socialos.data.ContactMessagePreview>, Boolean> {
    require(pageSize > 0)
    return rows.take(pageSize) to (rows.size > pageSize)
}

internal fun escapeSqlLikeQuery(query: String): String = query.trim()
    .replace("\\", "\\\\")
    .replace("%", "\\%")
    .replace("_", "\\_")

internal fun suggestPhoneMatches(
    phoneNumbers: List<String>,
    candidates: List<ParticipantCandidate>
): List<ParticipantCandidate> {
    val numbers = phoneNumbers.map { it.filter(Char::isDigit) }.filter { it.length >= 7 }.toSet()
    if (numbers.isEmpty()) return emptyList()
    return candidates.filter { candidate ->
        candidate.linkedContactId == null && candidate.senderLabel.filter(Char::isDigit).let { it.length >= 7 && it in numbers }
    }.distinctBy { it.conversationKey to it.senderLabel }
}


internal fun chunkMessageIdsForLookup(messageIds: List<Long>, chunkSize: Int = 400): List<List<Long>> {
    require(chunkSize in 1..900)
    return messageIds.distinct().chunked(chunkSize)
}

internal fun isCurrentInsightHistoryRequest(
    currentGeneration: Int,
    requestGeneration: Int,
    currentInsightId: String?,
    requestedInsightId: String
): Boolean =
    currentGeneration == requestGeneration &&
        currentInsightId != null &&
        currentInsightId == requestedInsightId

internal enum class ProfileMessageDirection {
    ALL,
    INCOMING,
    OUTGOING
}

internal fun filterContactMessagePreviews(
    messages: List<app.socialos.data.ContactMessagePreview>,
    query: String,
    direction: ProfileMessageDirection = ProfileMessageDirection.ALL
): List<app.socialos.data.ContactMessagePreview> {
    val normalized = query.trim()
    return messages.filter { message ->
        val directionMatches = when (direction) {
            ProfileMessageDirection.ALL -> true
            ProfileMessageDirection.INCOMING -> !message.isOutgoing
            ProfileMessageDirection.OUTGOING -> message.isOutgoing
        }
        directionMatches && (normalized.isEmpty() ||
            message.conversationLabel.contains(normalized, ignoreCase = true) ||
            message.sender.contains(normalized, ignoreCase = true) ||
            (message.isOutgoing && "You".contains(normalized, ignoreCase = true)) ||
            message.body.contains(normalized, ignoreCase = true))
    }
}

internal fun isCurrentProfileMessagePageRequest(
    currentGeneration: Int,
    requestGeneration: Int,
    currentContactId: String?,
    requestedContactId: String
): Boolean =
    currentGeneration == requestGeneration &&
        currentContactId != null &&
        currentContactId == requestedContactId

internal data class ContactMessagePageSlice(
    val messages: List<app.socialos.data.ContactMessagePreview>,
    val hasMore: Boolean
)

internal fun splitContactMessagePage(
    rows: List<app.socialos.data.ContactMessagePreview>,
    pageSize: Int
): ContactMessagePageSlice {
    require(pageSize > 0)
    return ContactMessagePageSlice(rows.take(pageSize), rows.size > pageSize)
}

internal fun appendContactMessagePage(
    existing: List<app.socialos.data.ContactMessagePreview>,
    nextPage: List<app.socialos.data.ContactMessagePreview>
): List<app.socialos.data.ContactMessagePreview> {
    return (existing + nextPage).distinctBy { it.messageId }
}

/** Groups the already newest-first person timeline by the device-local calendar date. */
internal fun groupContactMessagePreviewsByLocalDate(
    messages: List<app.socialos.data.ContactMessagePreview>
): List<Pair<String, List<app.socialos.data.ContactMessagePreview>>> {
    val formatter = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
    return messages.groupBy { formatter.format(java.util.Date(it.receivedAt)) }
        .map { (date, entries) -> date to entries }
}

internal enum class PeopleListState { LOADING, ERROR, EMPTY, CONTENT }

internal fun resolvePeopleListState(
    loaded: Boolean,
    hasError: Boolean,
    peopleCount: Int
): PeopleListState = when {
    !loaded -> PeopleListState.LOADING
    hasError -> PeopleListState.ERROR
    peopleCount == 0 -> PeopleListState.EMPTY
    else -> PeopleListState.CONTENT
}

internal fun filterPeopleByName(people: List<ContactIdentity>, query: String): List<ContactIdentity> {
    val normalized = query.trim()
    return if (normalized.isEmpty()) people else people.filter {
        it.displayName.contains(normalized, ignoreCase = true)
    }
}

internal fun filterParticipantCandidates(
    candidates: List<ParticipantCandidate>,
    query: String,
    onlyUnlinked: Boolean = false
): List<ParticipantCandidate> {
    val normalized = query.trim()
    return candidates.filter { candidate ->
        (!onlyUnlinked || candidate.linkedContactId == null) &&
            (normalized.isEmpty() || candidate.senderLabel.contains(normalized, ignoreCase = true) ||
                candidate.conversationLabel.contains(normalized, ignoreCase = true) ||
                candidate.linkedContactName.orEmpty().contains(normalized, ignoreCase = true))
    }
}

internal fun pendingRelationshipSuggestionsForPerson(
    personId: String,
    suggestions: List<RelationshipSuggestionWithPeople>
): List<RelationshipSuggestionWithPeople> {
    if (personId.isBlank()) return emptyList()
    return suggestions.filter { suggestion ->
        suggestion.suggestion.personAId == personId || suggestion.suggestion.personBId == personId
    }
}

internal fun confirmedRelationshipProfiles(
    personId: String,
    people: List<ContactIdentity>,
    links: List<RelationshipLink>
): List<Pair<ContactIdentity, RelationshipLink>> {
    if (personId.isBlank()) return emptyList()
    return links.asSequence()
        .filter { it.personAId == personId || it.personBId == personId }
        .mapNotNull { link ->
            val otherId = if (link.personAId == personId) link.personBId else link.personAId
            if (otherId == personId) null
            else people.firstOrNull { it.contactId == otherId }?.let { it to link }
        }
        .distinctBy { it.first.contactId }
        .toList()
}

internal fun pushProfileNavigationTarget(
    stack: List<String>,
    currentProfileId: String,
    maxDepth: Int = 12
): List<String> {
    if (maxDepth <= 0) return emptyList()
    if (currentProfileId.isBlank()) return stack.takeLast(maxDepth)
    if (stack.lastOrNull() == currentProfileId) return stack.takeLast(maxDepth)
    return (stack + currentProfileId).takeLast(maxDepth)
}

internal fun popProfileNavigationTarget(
    stack: List<String>,
    people: List<ContactIdentity>
): Pair<ContactIdentity?, List<String>> {
    if (stack.isEmpty()) return null to stack
    for (index in stack.lastIndex downTo 0) {
        val previous = people.firstOrNull { it.contactId == stack[index] }
        if (previous != null) return previous to stack.take(index)
    }
    return null to emptyList()
}

@Composable
internal fun ContactsManagerCard(
    localModelRuntime: LocalModelRuntimeAdapter,
    initialContactId: String? = null,
    onProfileOpened: () -> Unit = {},
    onOpenLocalAiForPerson: (String) -> Unit = {},
    onOpenRelationshipMapForPerson: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localModelState by localModelRuntime.state.collectAsState()
    var contacts by remember { mutableStateOf<List<ContactIdentity>>(emptyList()) }
    var contactsLoaded by remember { mutableStateOf(false) }
    var contactsLoadError by remember { mutableStateOf<String?>(null) }
    var contactsRetryToken by remember { mutableIntStateOf(0) }
    var candidates by remember { mutableStateOf<List<ParticipantCandidate>>(emptyList()) }
    var relationshipLinks by remember { mutableStateOf<List<RelationshipLink>>(emptyList()) }
    var newName by remember { mutableStateOf("") }
    var peopleSearchQuery by remember { mutableStateOf("") }
    var peopleSortMode by rememberSaveable { mutableStateOf("name") }
    var participantSearchQuery by remember { mutableStateOf("") }
    var onlyShowUnlinked by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf<ParticipantCandidate?>(null) }
    var editing by remember { mutableStateOf<ContactIdentity?>(null) }
    var editName by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<ContactIdentity?>(null) }
    var avatarEditing by remember { mutableStateOf<ContactIdentity?>(null) }
    var viewingProfile by remember { mutableStateOf<ContactIdentity?>(null) }
    var profileNavigationStack by remember { mutableStateOf<List<String>>(emptyList()) }
    var profileMessages by remember { mutableStateOf<List<app.socialos.data.ContactMessagePreview>>(emptyList()) }
    var profileMessagesLoadGeneration by remember { mutableIntStateOf(0) }
    var profileImportSources by remember { mutableStateOf<List<ContactSourceImport>>(emptyList()) }
    var profileImportPlatforms by remember { mutableStateOf<List<String>>(emptyList()) }
    var profileImportPlatformsLoading by remember { mutableStateOf(false) }
    var profileImportPlatformsError by remember { mutableStateOf<String?>(null) }
    var profileImportPlatformsRetryToken by remember { mutableIntStateOf(0) }
    var profileImportSourcesHasMore by remember { mutableStateOf(false) }
    var profileImportSourcesLoadingMore by remember { mutableStateOf(false) }
    var profileImportSourceSearchResults by remember { mutableStateOf<List<ContactSourceImport>?>(null) }
    var profileImportSourceSearchResultCount by remember { mutableIntStateOf(0) }
    var profileImportSourceSearchHasMore by remember { mutableStateOf(false) }
    var profileImportSourceSearchLoading by remember { mutableStateOf(false) }
    var profileImportSourceSearchLoadingMore by remember { mutableStateOf(false) }
    var profileImportSourceSearchError by remember { mutableStateOf<String?>(null) }
    var profileImportSourceSearchLoadMoreError by remember { mutableStateOf<String?>(null) }
    var profileImportSourceSearchRetryToken by remember { mutableIntStateOf(0) }
    var profileImportPlatformFilter by remember { mutableStateOf<String?>(null) }
    var profileImportSourceQuery by remember { mutableStateOf("") }
    var profileMessagesLoading by remember { mutableStateOf(false) }
    var profileMessagesLoadingMore by remember { mutableStateOf(false) }
    var profileMessagesHasMore by remember { mutableStateOf(false) }
    var profileMessageQuery by remember { mutableStateOf("") }
    var profileSearchResults by remember { mutableStateOf<List<app.socialos.data.ContactMessagePreview>?>(null) }
    var profileSearchLoading by remember { mutableStateOf(false) }
    var profileSearchLoadingMore by remember { mutableStateOf(false) }
    var profileSearchHasMore by remember { mutableStateOf(false) }
    var profileSearchGeneration by remember { mutableIntStateOf(0) }
    var profileMessageDirection by remember { mutableStateOf(ProfileMessageDirection.ALL) }
    var profilePlatformFilter by remember { mutableStateOf<String?>(null) }
    var communicationPatterns by remember { mutableStateOf<CommunicationPatternSummary?>(null) }
    var communicationPatternExamples by remember { mutableStateOf<List<SocialMessage>>(emptyList()) }
    var communicationPatternsLoading by remember { mutableStateOf(false) }
    var communicationPatternsProgress by remember { mutableStateOf("") }
    var profileInsights by remember { mutableStateOf<List<PersonInsight>>(emptyList()) }
    var profileRelationshipSuggestions by remember { mutableStateOf<List<RelationshipSuggestionWithPeople>>(emptyList()) }
    var profileEvidence by remember { mutableStateOf<Map<String, List<PersonInsightEvidence>>>(emptyMap()) }
    var expandedInsightEvidenceIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var profileEvidenceMessages by remember { mutableStateOf<Map<Long, InsightHistoryMessagePreview>>(emptyMap()) }
    var pendingProfileUpdates by remember { mutableStateOf<List<PendingPersonInsightUpdate>>(emptyList()) }
    var pendingUpdateEvidence by remember { mutableStateOf<Map<String, List<PendingPersonInsightUpdateEvidence>>>(emptyMap()) }
    var pendingUpdateMessages by remember { mutableStateOf<Map<Long, InsightHistoryMessagePreview>>(emptyMap()) }
    var analysingProfile by remember { mutableStateOf(false) }
    var autoModelAnalysisContactId by remember { mutableStateOf<String?>(null) }
    var analysisStatus by remember { mutableStateOf("") }
    var editingInsight by remember { mutableStateOf<PersonInsight?>(null) }
    var editedInsightStatement by remember { mutableStateOf("") }
    var profileInsightsLoading by remember { mutableStateOf(false) }
    var historyForInsight by remember { mutableStateOf<PersonInsight?>(null) }
    var insightHistory by remember { mutableStateOf<List<PersonInsightHistory>>(emptyList()) }
    var insightHistoryQuery by remember { mutableStateOf("") }
    var insightHistoryMessages by remember { mutableStateOf<Map<Long, InsightHistoryMessagePreview>>(emptyMap()) }
    var insightHistoryLoading by remember { mutableStateOf(false) }
    var insightHistoryLoadGeneration by remember { mutableStateOf(0) }
    var insightReviewBusyId by remember { mutableStateOf<String?>(null) }
    var insightReviewStatus by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("PhoenixOS organises people from your chats and only asks when a match is unclear.") }
    var groupingBusyLabel by remember { mutableStateOf<String?>(null) }

    suspend fun refresh() {
        val result = DatabaseAccess.scope.withAccess {
            val dao = LocalDatabase.get(context).archiveDao()
            Triple(dao.contacts(), dao.participantCandidates(), dao.relationshipLinks())
        }
        contacts = result.first
        candidates = result.second
        relationshipLinks = result.third
    }

    LaunchedEffect(contactsRetryToken) {
        contactsLoaded = false
        contactsLoadError = null
        try {
            refresh()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            contactsLoadError = "People could not be loaded from local storage. Your saved data has not been changed."
        } finally {
            contactsLoaded = true
        }
    }

    val peopleListState = resolvePeopleListState(contactsLoaded, contactsLoadError != null, contacts.size)

    LaunchedEffect(initialContactId, contacts) {
        val target = initialContactId?.let { id -> contacts.firstOrNull { it.contactId == id } }
        if (target != null) {
            viewingProfile = target
            onProfileOpened()
        }
    }

    LaunchedEffect(viewingProfile?.contactId) {
        val requestedContactId = viewingProfile?.contactId
        profileRelationshipSuggestions = emptyList()
        if (requestedContactId.isNullOrBlank()) return@LaunchedEffect
        val suggestions = runCatchingCancellable {
            DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context).archiveDao()
                    .pendingRelationshipSuggestionsForPersonWithPeople(requestedContactId, 3)
            }
        }.getOrDefault(emptyList())
        if (viewingProfile?.contactId == requestedContactId) {
            profileRelationshipSuggestions = pendingRelationshipSuggestionsForPerson(requestedContactId, suggestions)
        }
    }

    LaunchedEffect(viewingProfile?.contactId, localModelState.ready, profileInsightsLoading) {
        delay(100)
        val person = viewingProfile ?: return@LaunchedEffect
        // Deterministic full-history maintenance now runs from the durable background queue.
        // Opening a profile must not trigger a second full-archive scan.
        val shouldRunDeterministic = false
        val shouldRunModel = localModelState.ready && autoModelAnalysisContactId != person.contactId
        if (profileInsightsLoading || analysingProfile ||
            (!shouldRunDeterministic && !shouldRunModel)
        ) return@LaunchedEffect

        analysingProfile = true
        analysisStatus = if (shouldRunModel) {
            "PhoenixOS is reviewing this person's linked messages and refreshing their People card…"
        } else {
            "PhoenixOS is reviewing linked messages and refreshing evidence-backed topics…"
        }
        try {
            val now = System.currentTimeMillis()
            // Deterministic analysis scans every linked incoming message. Model context,
            // when a local model is ready, is sampled evenly across that same full history.
            val totalIncomingMessages = DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context).archiveDao().countIncomingMessagesForContactAnalysis(person.contactId)
            }
            val sampleOffsets = if (shouldRunModel) {
                personMemorySampleIndices(totalIncomingMessages, 24)
            } else emptyList()
            val modelPromptMessages = ArrayList<SocialMessage>(sampleOffsets.size)
            var nextSampleOffset = 0
            val accumulator = if (shouldRunDeterministic) {
                LocalPersonInsightAnalyzer.newAccumulator(person.contactId, now)
            } else null
            var beforeReceivedAt: Long? = null
            var beforeMessageId: Long? = null
            var processedMessages = 0
            while (true) {
                val page = DatabaseAccess.scope.withAccess {
                    LocalDatabase.get(context).archiveDao().incomingMessagesForContactAnalysisPage(
                        person.contactId, 250, beforeReceivedAt, beforeMessageId
                    )
                }
                if (page.isEmpty()) break
                accumulator?.addPage(page)
                if (shouldRunModel) {
                    page.forEachIndexed { index, message ->
                        val absoluteIndex = processedMessages + index
                        if (nextSampleOffset < sampleOffsets.size &&
                            absoluteIndex == sampleOffsets[nextSampleOffset]
                        ) {
                            modelPromptMessages += message
                            nextSampleOffset += 1
                        }
                    }
                }
                processedMessages += page.size
                analysisStatus = "Reviewed $processedMessages of $totalIncomingMessages linked messages across the full history…"
                page.lastOrNull()?.let { last ->
                    beforeReceivedAt = last.receivedAt
                    beforeMessageId = last.id
                }
                kotlinx.coroutines.yield()
            }
            val deterministicDrafts = accumulator?.finish().orEmpty()
            val messages = modelPromptMessages.toList()
            val existingCardInsights = DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context).archiveDao().promptInsightsForContact(person.contactId)
            }
            var modelResponse = ""
            if (shouldRunModel && messages.size >= 3) {
                try {
                    localModelRuntime.resetConversation()
                    localModelRuntime.generate(
                        LocalModelPromptBuilder.buildPersonMemoryPrompt(person.displayName, messages, existingCardInsights)
                    )
                    modelResponse = localModelRuntime.state.value.response
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Deterministic source-linked observations still refresh the card if inference fails.
                } finally {
                    try {
                        localModelRuntime.resetConversation()
                    } catch (_: Exception) {
                        // Do not discard validated archive evidence if native conversation reset fails.
                    }
                }
            }
            val modelDrafts = if (shouldRunModel) {
                LocalPersonInsightAnalyzer.parseModelObservations(person.contactId, messages, modelResponse, now)
            } else emptyList()
            val drafts = (deterministicDrafts + modelDrafts).distinctBy { it.insight.insightId }
            val data = DatabaseAccess.scope.withAccess {
                val db = LocalDatabase.get(context)
                val archive = db.archiveDao()
                drafts.forEach { draft ->
                    archive.rememberObservedPersonInsight(draft.insight.copy(status = "active", origin = "observed"), draft.evidence)
                }
                val saved = archive.activePersonInsights(person.contactId)
                val evidence = saved.associate { it.insightId to archive.evidenceForInsight(it.insightId) }
                val evidenceIds = evidence.values.flatten().map { it.messageId }.distinct()
                val evidenceMessages = if (evidenceIds.isEmpty()) emptyList() else db.messageDao().historyMessagePreviewsByIds(evidenceIds)
                val updates = archive.pendingUpdatesForContact(person.contactId)
                val updateEvidence = updates.associate { it.insightId to archive.pendingUpdateEvidence(it.insightId) }
                val updateIds = updateEvidence.values.flatten().map { it.messageId }.distinct()
                val updateMessages = if (updateIds.isEmpty()) emptyList() else db.messageDao().historyMessagePreviewsByIds(updateIds)
                Triple(saved, evidence, Triple(evidenceMessages.associateBy { it.id }, updates, updateEvidence to updateMessages.associateBy { it.id }))
            }
            profileInsights = data.first
            profileEvidence = data.second
            profileEvidenceMessages = data.third.first
            pendingProfileUpdates = data.third.second
            pendingUpdateEvidence = data.third.third.first
            pendingUpdateMessages = data.third.third.second
            if (shouldRunModel) autoModelAnalysisContactId = person.contactId
            val evidenceCount = data.second.values.sumOf { it.size }
            analysisStatus = when {
                data.first.isEmpty() && !shouldRunModel ->
                    "Evidence-backed topics refreshed. Load a local model to add deeper semantic observations."
                data.first.isEmpty() ->
                    "No supported observations yet. PhoenixOS needs repeated source-message evidence before adding a People card memory."
                else ->
                    "People card refreshed · ${data.first.size} observation(s), ${evidenceCount} supporting message(s), " +
                        (if (shouldRunModel) "${modelDrafts.size} local-AI candidate(s)." else "local-model extraction deferred until a model is loaded.") +
                        if (data.third.second.isNotEmpty()) " ${data.third.second.size} changed/new-evidence update(s) await your review." else ""
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            analysisStatus = error.message ?: "PhoenixOS could not refresh this People card."
            if (shouldRunModel) autoModelAnalysisContactId = null
        } finally {
            analysingProfile = false
        }
    }

    LaunchedEffect(viewingProfile?.contactId, profileImportPlatformsRetryToken) {
        val requestedContactId = viewingProfile?.contactId
        if (requestedContactId == null) {
            profileImportPlatforms = emptyList()
            profileImportPlatformsError = null
            profileImportPlatformsLoading = false
            return@LaunchedEffect
        }
        profileImportPlatformsLoading = true
        profileImportPlatformsError = null
        val result: Pair<List<String>, String?> = try {
            val platforms = DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context).archiveDao().contactImportPlatforms(requestedContactId)
            }
            platforms to null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList<String>() to "Couldn't load all source platforms. Retry to refresh the filters."
        }
        if (viewingProfile?.contactId == requestedContactId) {
            profileImportPlatforms = result.first
            profileImportPlatformsError = result.second
            profileImportPlatformsLoading = false
        }
    }

    LaunchedEffect(viewingProfile?.contactId, profileImportPlatformFilter, profileImportSourceQuery, profileImportSourceSearchRetryToken) {
        val requestedContactId = viewingProfile?.contactId ?: return@LaunchedEffect
        val query = profileImportSourceQuery.trim()
        val platform = profileImportPlatformFilter?.trim()?.takeIf { it.isNotBlank() }
        if (query.isBlank() && platform == null) {
            profileImportSourceSearchResults = null
            profileImportSourceSearchResultCount = 0
            profileImportSourceSearchHasMore = false
            profileImportSourceSearchLoading = false
            profileImportSourceSearchLoadingMore = false
            profileImportSourceSearchError = null
            profileImportSourceSearchLoadMoreError = null
            return@LaunchedEffect
        }
        profileImportSourceSearchLoading = true
        profileImportSourceSearchLoadingMore = false
        profileImportSourceSearchError = null
        profileImportSourceSearchLoadMoreError = null
        profileImportSourceSearchResultCount = 0
        profileImportSourceSearchResults = emptyList()
        profileImportSourceSearchHasMore = false
        delay(250)
        val result = try {
            DatabaseAccess.scope.withAccess {
                val dao = LocalDatabase.get(context).archiveDao()
                val rows = dao.searchContactImportSources(requestedContactId, platform, query, PROFILE_IMPORT_SOURCE_PAGE_SIZE + 1, 0)
                val count = dao.countContactImportSources(requestedContactId, platform, query)
                Triple(rows, count, null as String?)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Triple(emptyList<ContactSourceImport>(), 0, "Couldn't search imported source records. Check local storage and try again.")
        }
        if (viewingProfile?.contactId == requestedContactId &&
            profileImportSourceQuery.trim() == query &&
            profileImportPlatformFilter?.trim()?.takeIf { it.isNotBlank() } == platform
        ) {
            profileImportSourceSearchResults = result.first.take(PROFILE_IMPORT_SOURCE_PAGE_SIZE)
            profileImportSourceSearchResultCount = result.second
            profileImportSourceSearchHasMore = result.first.size > PROFILE_IMPORT_SOURCE_PAGE_SIZE
            profileImportSourceSearchError = result.third
            profileImportSourceSearchLoading = false
        }
    }

    LaunchedEffect(viewingProfile?.contactId) {
        profileMessagesLoadGeneration += 1
        val contactId = viewingProfile?.contactId
        profileMessages = emptyList()
        profileImportSources = emptyList()
        profileImportPlatforms = emptyList()
        profileImportPlatformsError = null
        profileImportSourcesHasMore = false
        profileImportSourcesLoadingMore = false
        profileImportPlatformFilter = null
        profileImportSourceQuery = ""
        profileImportSourceSearchResults = null
        profileImportSourceSearchResultCount = 0
        profileImportSourceSearchHasMore = false
        profileImportSourceSearchLoading = false
        profileImportSourceSearchLoadingMore = false
        profileImportSourceSearchError = null
        profileImportSourceSearchLoadMoreError = null
        profileMessageQuery = ""
        profileSearchGeneration += 1
        profileSearchResults = null
        profileSearchLoading = false
        profileSearchLoadingMore = false
        profileSearchHasMore = false
        profileMessageDirection = ProfileMessageDirection.ALL
        profilePlatformFilter = null
        profileMessagesLoadingMore = false
        profileMessagesHasMore = false
        communicationPatterns = null
        communicationPatternExamples = emptyList()
        profileInsights = emptyList()
        profileEvidence = emptyMap()
        expandedInsightEvidenceIds = emptySet()
        profileEvidenceMessages = emptyMap()
        pendingProfileUpdates = emptyList()
        pendingUpdateEvidence = emptyMap()
        pendingUpdateMessages = emptyMap()
        analysisStatus = ""
        profileMessagesLoading = contactId != null
        val initialSourcePage = if (contactId == null) emptyList() else runCatchingCancellable {
            DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context).archiveDao().contactImportSources(
                    contactId,
                    PROFILE_IMPORT_SOURCE_PAGE_SIZE + 1,
                    0
                )
            }
        }.getOrDefault(emptyList())
        profileImportSources = initialSourcePage.take(PROFILE_IMPORT_SOURCE_PAGE_SIZE)
        profileImportSourcesHasMore = initialSourcePage.size > PROFILE_IMPORT_SOURCE_PAGE_SIZE
        val initialMessageRows = if (contactId == null) emptyList() else runCatchingCancellable {
            DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context).archiveDao().contactMessagesPage(contactId, PROFILE_MESSAGE_PAGE_SIZE + 1, null, null)
            }
        }.getOrDefault(emptyList())
        val initialMessagePage = splitContactMessagePage(initialMessageRows, PROFILE_MESSAGE_PAGE_SIZE)
        profileMessages = initialMessagePage.messages
        profileMessagesHasMore = initialMessagePage.hasMore
        profileMessagesLoading = false
        communicationPatternsLoading = contactId != null
        communicationPatternsProgress = if (contactId == null) "" else "Reviewing linked message history…"
        val communicationData = if (contactId == null) null else runCatchingCancellable {
            // Keyset pages cover the complete linked history; the accumulator retains bounded counters and five examples.
            val accumulator = CommunicationPatternAnalyzer.newAccumulator()
            var beforeReceivedAt: Long? = null
            var beforeMessageId: Long? = null
            var processedCount = 0
            var page: List<SocialMessage>
            do {
                page = DatabaseAccess.scope.withAccess {
                    LocalDatabase.get(context).messageDao().contextMessagesForContactPage(
                        contactId, 250, beforeReceivedAt, beforeMessageId
                    )
                }
                accumulator.addNewestFirst(page)
                processedCount += page.size
                communicationPatternsProgress = "Reviewed $processedCount linked messages…"
                page.lastOrNull()?.let { last ->
                    beforeReceivedAt = last.receivedAt
                    beforeMessageId = last.id
                }
                kotlinx.coroutines.yield()
            } while (page.size == 250)
            val summary = accumulator.finish()
            val examples = if (summary.sampleMessageIds.isEmpty()) emptyList() else {
                DatabaseAccess.scope.withAccess {
                    LocalDatabase.get(context).messageDao().messagesByIds(summary.sampleMessageIds)
                }
            }
            summary to examples.sortedWith(compareByDescending<SocialMessage> { it.receivedAt }.thenBy { it.id })
        }.getOrNull()
        communicationPatterns = communicationData?.first
        communicationPatternExamples = communicationData?.second.orEmpty()
        communicationPatternsLoading = false
        communicationPatternsProgress = ""
        profileInsightsLoading = contactId != null
        val insightData = if (contactId == null) Triple(emptyList<PersonInsight>(), emptyMap<String, List<PersonInsightEvidence>>(), emptyList<PendingPersonInsightUpdate>() to (emptyMap<String, List<PendingPersonInsightUpdateEvidence>>() to emptyMap<Long, InsightHistoryMessagePreview>())) else runCatchingCancellable {
            DatabaseAccess.scope.withAccess {
                val dao = LocalDatabase.get(context).archiveDao()
                val insights = dao.activePersonInsights(contactId)
                val updates = dao.pendingUpdatesForContact(contactId)
                val updateEvidence = updates.associate { update -> update.insightId to dao.pendingUpdateEvidence(update.insightId) }
                val updateIds = updateEvidence.values.flatten().map { it.messageId }.distinct()
                val updateMessages = if (updateIds.isEmpty()) emptyList() else LocalDatabase.get(context).messageDao().historyMessagePreviewsByIds(updateIds)
                Triple(insights, insights.associate { insight -> insight.insightId to dao.evidenceForInsight(insight.insightId) }, updates to (updateEvidence to updateMessages.associateBy { it.id }))
            }
        }.getOrDefault(Triple(emptyList<PersonInsight>(), emptyMap<String, List<PersonInsightEvidence>>(), emptyList<PendingPersonInsightUpdate>() to (emptyMap<String, List<PendingPersonInsightUpdateEvidence>>() to emptyMap<Long, InsightHistoryMessagePreview>())))
        profileInsights = insightData.first
        profileEvidence = insightData.second
        pendingProfileUpdates = insightData.third.first
        pendingUpdateEvidence = insightData.third.second.first
        pendingUpdateMessages = insightData.third.second.second
        profileInsightsLoading = false
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth().animateContentSize()) {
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
                            DatabaseAccess.scope.withAccess {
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

            if (peopleListState == PeopleListState.LOADING) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Loading saved people…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else if (peopleListState == PeopleListState.ERROR) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(contactsLoadError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        TextButton(onClick = { contactsRetryToken += 1 }) {
                            Text("Retry loading people")
                        }
                    }
                }
            } else if (peopleListState == PeopleListState.CONTENT) {
                Text("Saved people · ${contacts.size}", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = peopleSearchQuery,
                    onValueChange = { peopleSearchQuery = it },
                    label = { Text("Search saved people") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val senderLinkCounts = remember(candidates) {
                    candidates.mapNotNull { it.linkedContactId }
                        .groupingBy { it }
                        .eachCount()
                }
                val visibleContacts = remember(contacts, peopleSearchQuery, peopleSortMode, senderLinkCounts) {
                    val filtered = filterPeopleByName(contacts, peopleSearchQuery)
                    when (peopleSortMode) {
                        "linked" -> filtered.sortedWith(
                            compareByDescending<ContactIdentity> { person ->
                                senderLinkCounts[person.contactId] ?: 0
                            }.thenBy { it.displayName.lowercase() }
                        )
                        else -> filtered.sortedBy { it.displayName.lowercase() }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sort", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilterChip(
                        selected = peopleSortMode == "name",
                        onClick = { peopleSortMode = "name" },
                        label = { Text("Name") }
                    )
                    FilterChip(
                        selected = peopleSortMode == "linked",
                        onClick = { peopleSortMode = "linked" },
                        label = { Text("Most linked") }
                    )
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${visibleContacts.size} of ${contacts.size} people",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (peopleSearchQuery.isNotEmpty()) {
                        TextButton(onClick = { peopleSearchQuery = "" }) { Text("Clear search") }
                    }
                }
                if (visibleContacts.isEmpty()) {
                    Text("No saved person matches this search.", style = MaterialTheme.typography.bodySmall)
                }
                visibleContacts.forEach { person ->
                    Row(Modifier.fillMaxWidth().animateContentSize(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.weight(1f).clickable { viewingProfile = person },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AvatarBadge(person.avatarKey, "${person.displayName} avatar")
                            Column {
                                Text(person.displayName, style = MaterialTheme.typography.bodyLarge)
                                if (person.organization.isNotBlank()) Text(person.organization, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${senderLinkCounts[person.contactId] ?: 0} linked sender labels · View profile", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        TextButton(onClick = { avatarEditing = person }) { Text("Avatar") }
                        TextButton(onClick = { editing = person; editName = person.displayName }) { Text("Rename") }
                        TextButton(onClick = { deleting = person }) { Text("Delete") }
                    }
                }
            }
            AnimatedVisibility(
                visible = peopleListState == PeopleListState.EMPTY,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().animateContentSize(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                "◎",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("PhoenixOS will organise your people", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Import a chat and PhoenixOS will create people cards automatically. If two chats might belong to the same person, it will ask before combining them.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            val identityGroupSuggestions = remember(candidates, contacts) {
                suggestParticipantIdentityGroups(candidates, contacts)
                    .sortedByDescending { it.rankingScore }
            }
            if (identityGroupSuggestions.isNotEmpty()) {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("A quick question about these chats", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "These chats may be with the same person. PhoenixOS has already handled clear phone and email matches. Please confirm only when a name could belong to more than one person.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        identityGroupSuggestions.take(5).forEach { suggestion ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(suggestion.senderLabel, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${suggestion.conversationCount} ${if (suggestion.conversationCount == 1) "chat" else "chats"} · ${suggestion.messageCount} messages",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    when {
                                        suggestion.matchReason.startsWith("Exact normalised full-name") -> "This name matches one person already saved."
                                        suggestion.matchReason.contains("already linked") -> "One of these chats is already connected to this person."
                                        else -> "The same full name appears in more than one chat."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    when {
                                        suggestion.matchReason.startsWith("Exact normalised full-name") -> "The name matches a person in your saved people list."
                                        suggestion.matchReason.contains("already linked") -> "One chat is already connected to this person."
                                        else -> "The same full name appears in multiple chats."
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                                TextButton(
                                    enabled = groupingBusyLabel == null,
                                    onClick = {
                                        if (groupingBusyLabel == null) {
                                            groupingBusyLabel = suggestion.normalizedLabel
                                            scope.launch {
                                                val now = System.currentTimeMillis()
                                                val targetId = suggestion.matchingContactId ?: UUID.randomUUID().toString()
                                                val links = suggestion.candidates.map { candidate ->
                                                    ParticipantContactLink(
                                                        conversationKey = candidate.conversationKey,
                                                        senderLabel = candidate.senderLabel,
                                                        contactId = targetId,
                                                        linkedAt = now,
                                                        confirmation = "user_confirmed_group"
                                                    )
                                                }
                                                val result = runCatchingCancellable {
                                                    DatabaseAccess.scope.withAccess {
                                                        val dao = LocalDatabase.get(context).archiveDao()
                                                        if (suggestion.matchingContactId != null) {
                                                            dao.confirmParticipantContactLinks(links)
                                                        } else {
                                                            dao.createContactAndLinkParticipants(
                                                                ContactIdentity(targetId, suggestion.senderLabel, now, now),
                                                                links
                                                            )
                                                        }
                                                    }
                                                }
                                                result.onSuccess { saved ->
                                                    status = if (saved) {
                                                        "Grouped ${suggestion.conversationCount} conversations under ${suggestion.senderLabel}."
                                                    } else {
                                                        "That identity group could not be saved; no partial group was applied."
                                                    }
                                                    if (saved) {
                                                        PersonInsightAnalysisWorkQueue.enqueueContactAndDrain(
                                                            context.applicationContext, targetId
                                                        )
                                                    }
                                                    refresh()
                                                }.onFailure {
                                                    status = "Could not save that identity group. Existing links were left unchanged."
                                                }
                                                groupingBusyLabel = null
                                            }
                                        }
                                    }
                                ) {
                                    Text(
                                        when {
                                            groupingBusyLabel == suggestion.normalizedLabel -> "Grouping…"
                                            suggestion.matchingContactId != null -> "Yes, this is the same person"
                                            else -> "Group these chats"
                                        }
                                    )
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }

            HorizontalDivider()
            Text("People in your imported chats", style = MaterialTheme.typography.titleSmall)
            if (candidates.isEmpty()) Text("Import a conversation to see its participant labels here.", style = MaterialTheme.typography.bodySmall)
            else {
                OutlinedTextField(
                    value = participantSearchQuery,
                    onValueChange = { participantSearchQuery = it },
                    label = { Text("Search a person or chat") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = onlyShowUnlinked,
                        onClick = { onlyShowUnlinked = !onlyShowUnlinked },
                        label = { Text("Only unlinked") }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${filterParticipantCandidates(candidates, participantSearchQuery, onlyShowUnlinked).size} shown · ${candidates.count { it.linkedContactId == null }} unlinked total",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val visibleCandidates = filterParticipantCandidates(candidates, participantSearchQuery, onlyShowUnlinked)
                if (participantSearchQuery.isNotEmpty() || onlyShowUnlinked) {
                    TextButton(onClick = {
                        participantSearchQuery = ""
                        onlyShowUnlinked = false
                    }) { Text("Clear participant filters") }
                }
                if (visibleCandidates.isEmpty()) {
                    Text("No sender labels match this search.", style = MaterialTheme.typography.bodySmall)
                }
                visibleCandidates.forEach { candidate ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(candidate.senderLabel, style = MaterialTheme.typography.bodyLarge)
                    Text("${candidate.conversationLabel} · ${candidate.messageCount} messages", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(candidate.linkedContactName?.let { "Linked to $it" } ?: "Not linked", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { linking = candidate }) { Text(if (candidate.linkedContactId == null) "Link" else "Change") }
                        if (candidate.linkedContactId != null) TextButton(onClick = {
                            scope.launch {
                                val affectedContactId = DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao().unlinkParticipantAndRefresh(
                                        candidate.conversationKey, candidate.senderLabel, System.currentTimeMillis()
                                    )
                                }
                                affectedContactId?.let {
                                    PersonInsightAnalysisWorkQueue.drain(context.applicationContext)
                                }
                                refresh()
                            }
                        }) { Text("Unlink") }
                    }
                    HorizontalDivider()
                }
                }
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    viewingProfile?.let { person ->
        var showExtendedProfileDetails by rememberSaveable(person.contactId) { mutableStateOf(false) }
        val linked = candidates.filter { it.linkedContactId == person.contactId }
        val totalMessages = linked.sumOf { it.messageCount }
        val conversationCount = linked.map { it.conversationKey }.distinct().size
        val connectedPeople = confirmedRelationshipProfiles(person.contactId, contacts, relationshipLinks)
        val visibleProfileMessages = profileSearchResults ?: filterContactMessagePreviews(profileMessages, profileMessageQuery, profileMessageDirection)
        AlertDialog(
            onDismissRequest = {
                viewingProfile = null
                profileNavigationStack = emptyList()
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AvatarBadge(person.avatarKey, "${person.displayName} avatar")
                    Column(Modifier.weight(1f)) {
                        Text(person.displayName, style = MaterialTheme.typography.titleLarge)
                        Text("People card", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (profileNavigationStack.isNotEmpty()) {
                        TextButton(onClick = {
                            val (previousProfile, remainingStack) =
                                popProfileNavigationTarget(profileNavigationStack, contacts)
                            profileNavigationStack = remainingStack
                            viewingProfile = previousProfile
                        }) { Text("Back") }
                    }
                }
            },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()).animateContentSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AuroraGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Text(
                            "$conversationCount linked chats · $totalMessages messages",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onOpenLocalAiForPerson(person.contactId) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Ask AI") }
                            OutlinedButton(
                                onClick = { onOpenRelationshipMapForPerson(person.contactId) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Connections") }
                        }
                    }
                    if (profileInsights.isNotEmpty()) {
                        Text("Overview", style = MaterialTheme.typography.titleSmall)
                        profileInsights.take(2).forEach { insight ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(insight.category, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Text(insight.statement, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        if (insight.origin == "user_confirmed") "Confirmed by you" else "Observed in linked messages",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            "No evidence-backed highlights yet. More imported conversation history may help PhoenixOS build this profile.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (profileRelationshipSuggestions.isNotEmpty()) {
                        Text("Possible connections", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "These are evidence-backed suggestions, not confirmed relationships. They do not appear as map connections until you approve them.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        profileRelationshipSuggestions.take(3).forEach { item ->
                            val otherName = if (item.suggestion.personAId == person.contactId) item.personBName else item.personAName
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text(otherName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                        Text("NOT CONFIRMED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                    }
                                    Text(item.suggestion.relationshipLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Text(item.suggestion.rationale, style = MaterialTheme.typography.bodySmall)
                                    Text("${item.evidenceCount} supporting messages", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    TextButton(
                                        onClick = { onOpenRelationshipMapForPerson(person.contactId) },
                                        modifier = Modifier.align(Alignment.End)
                                    ) { Text("Review in network") }
                                }
                            }
                        }
                    }
                    TextButton(
                        onClick = { showExtendedProfileDetails = !showExtendedProfileDetails },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (showExtendedProfileDetails) "Show less" else "More about " + person.displayName)
                    }
                    AnimatedVisibility(
                        visible = showExtendedProfileDetails,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (person.phoneNumbers.isNotBlank() || person.emailAddresses.isNotBlank() || person.organization.isNotBlank() || person.notes.isNotBlank()) {
                        Text("Address book details", style = MaterialTheme.typography.titleSmall)
                        if (person.organization.isNotBlank()) Text("Organisation: ${person.organization}", style = MaterialTheme.typography.bodySmall)
                        person.phoneNumbers.lines().filter { it.isNotBlank() }.forEach { Text("Phone: $it", style = MaterialTheme.typography.bodySmall) }
                        person.emailAddresses.lines().filter { it.isNotBlank() }.forEach { Text("Email: $it", style = MaterialTheme.typography.bodySmall) }
                        if (person.notes.isNotBlank()) Text("Notes: ${person.notes}", style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider()
                    }
                    val phoneMatches = suggestPhoneMatches(person.phoneNumbers.lines(), candidates)
                    if (phoneMatches.isNotEmpty()) {
                        Text("Possible chat matches", style = MaterialTheme.typography.titleSmall)
                        Text("These sender labels contain a phone number from this address-book contact. Nothing is linked until you confirm each match.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        phoneMatches.forEach { match ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(match.senderLabel, style = MaterialTheme.typography.bodyMedium)
                                    Text(match.conversationLabel, style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = {
                                    scope.launch {
                                        val previousContactId = DatabaseAccess.scope.withAccess {
                                            LocalDatabase.get(context).archiveDao().changeParticipantContactLinkAndRefresh(
                                                ParticipantContactLink(match.conversationKey, match.senderLabel, person.contactId, System.currentTimeMillis()),
                                                System.currentTimeMillis()
                                            )
                                        }
                                        previousContactId?.takeIf { it != person.contactId }?.let {
                                            PersonInsightAnalysisWorkQueue.drain(context.applicationContext)
                                        }
                                        PersonInsightAnalysisWorkQueue.enqueueContactAndDrain(
                                            context.applicationContext, person.contactId
                                        )
                                        status = "Confirmed ${match.senderLabel} as ${person.displayName}."
                                        refresh()
                                    }
                                }) { Text("Yes, this is the same person") }
                            }
                        }
                        HorizontalDivider()
                    }
                    HorizontalDivider()
                    Text("Confirmed relationships: " + connectedPeople.size, style = MaterialTheme.typography.titleSmall)
                    if (connectedPeople.isEmpty()) {
                        Text("No person-to-person relationships have been confirmed for this profile.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        connectedPeople.forEach { (other, link) ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AvatarBadge(other.avatarKey, "${other.displayName} avatar")
                                Column(Modifier.weight(1f)) {
                                    Text(other.displayName, style = MaterialTheme.typography.bodyMedium)
                                    Text(link.relationshipLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    if (link.note.isNotBlank()) Text(link.note, style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = {
                                    profileNavigationStack = pushProfileNavigationTarget(profileNavigationStack, person.contactId)
                                    viewingProfile = other
                                }) { Text("View profile") }
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("Linked sender labels", style = MaterialTheme.typography.titleSmall)
                    if (linked.isEmpty()) {
                        Text("No sender labels are linked to this person yet. Link labels from imported conversations to build this profile.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        linked.groupBy { it.conversationKey }.values.forEach { entries ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(entries.first().conversationLabel, style = MaterialTheme.typography.labelLarge)
                                entries.forEach { entry ->
                                    Text("${entry.senderLabel} · ${entry.messageCount} messages", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("Source files behind this profile", style = MaterialTheme.typography.titleSmall)
                    if (profileImportSources.isEmpty()) {
                        Text("No source files are currently linked to this person. Sources appear here after you confirm a sender-label link.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("Only imports from conversations where you explicitly linked this sender are shown. Load more to browse beyond the first 50 records.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val platformCoverage = summarizePersonPlatformCoverage(profileImportSources)
                        if (platformCoverage.isNotEmpty()) {
                            Text("Platform coverage · latest 50 linked source records", style = MaterialTheme.typography.labelLarge)
                        Text("Message totals and dates describe imported export files, not the person's last interaction.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            platformCoverage.forEach { summary ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "${summary.platform} · ${summary.sourceFileCount} imported file(s)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        "${summary.exportedMessageCount} exported messages in these files · latest import " +
                                            java.text.DateFormat.getDateInstance().format(java.util.Date(summary.latestImportAt)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        val sourcePlatforms = profileImportPlatforms
                        if (profileImportPlatformsLoading) {
                            Text("Loading all linked source platforms…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        profileImportPlatformsError?.let { message ->
                            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = { profileImportPlatformsRetryToken++ }) {
                                Text("Retry platform filters")
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = profileImportPlatformFilter == null,
                                onClick = { profileImportPlatformFilter = null },
                                label = { Text("All sources") }
                            )
                            sourcePlatforms.forEach { platform ->
                                FilterChip(
                                    selected = profileImportPlatformFilter.equals(platform, ignoreCase = true),
                                    onClick = { profileImportPlatformFilter = platform },
                                    label = { Text(platform) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = profileImportSourceQuery,
                            onValueChange = { profileImportSourceQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Search imported source files") },
                            placeholder = { Text("Search all files, conversations, senders or IDs") }
                        )
                        Text("Search and platform filters cover all linked source records; results load in bounded pages.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val visibleImportSources = profileImportSourceSearchResults ?: filterPersonImportSources(
                            profileImportSources,
                            profileImportPlatformFilter,
                            profileImportSourceQuery
                        )
                        if (profileImportSourceSearchLoading) {
                            Text("Searching all linked source records…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        profileImportSourceSearchError?.let { message ->
                            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = { profileImportSourceSearchRetryToken++ }) {
                                Text("Retry source search")
                            }
                        }
                        Text(
                            if (profileImportSourceSearchResults != null) {
                                "Showing ${visibleImportSources.size} of ${profileImportSourceSearchResultCount} matching source records"
                            } else {
                                "Showing ${visibleImportSources.size} of ${profileImportSources.size} loaded source records"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (visibleImportSources.isEmpty() && !profileImportSourceSearchLoading && profileImportSourceSearchError == null) {
                            Text("No imported source files match this platform and search.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        visibleImportSources.forEach { source ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(source.sourceLabel, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${source.platform} · ${source.conversationLabel} · sender “${source.senderLabel}” · ${source.messageCount} exported messages · ${java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(source.importedAt))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (profileImportSourceSearchResults != null && profileImportSourceSearchHasMore) {
                            TextButton(
                                onClick = {
                                    val requestedContactId = person.contactId
                                    val requestedQuery = profileImportSourceQuery.trim()
                                    val requestedPlatform = profileImportPlatformFilter?.trim()?.takeIf { it.isNotBlank() }
                                    val offset = profileImportSourceSearchResults.orEmpty().size
                                    if (!profileImportSourceSearchLoadingMore) scope.launch {
                                        profileImportSourceSearchLoadingMore = true
                                        profileImportSourceSearchLoadMoreError = null
                                        val pageResult = try {
                                            DatabaseAccess.scope.withAccess {
                                                LocalDatabase.get(context).archiveDao().searchContactImportSources(
                                                    requestedContactId, requestedPlatform, requestedQuery,
                                                    PROFILE_IMPORT_SOURCE_PAGE_SIZE + 1, offset
                                                )
                                            }
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            null
                                        }
                                        if (viewingProfile?.contactId == requestedContactId &&
                                            profileImportSourceQuery.trim() == requestedQuery &&
                                            profileImportPlatformFilter?.trim()?.takeIf { it.isNotBlank() } == requestedPlatform
                                        ) {
                                            if (pageResult == null) {
                                                profileImportSourceSearchLoadMoreError = "Couldn't load more matching records. Your current results are still available."
                                            } else {
                                                profileImportSourceSearchResults = profileImportSourceSearchResults.orEmpty() +
                                                    pageResult.take(PROFILE_IMPORT_SOURCE_PAGE_SIZE)
                                                profileImportSourceSearchHasMore = pageResult.size > PROFILE_IMPORT_SOURCE_PAGE_SIZE
                                            }
                                            profileImportSourceSearchLoadingMore = false
                                        }
                                    }
                                },
                                enabled = !profileImportSourceSearchLoadingMore && !profileImportSourceSearchLoading
                            ) {
                                Text(when {
                                    profileImportSourceSearchLoadingMore -> "Loading more matches…"
                                    profileImportSourceSearchLoadMoreError != null -> "Retry loading matches"
                                    else -> "Load more matching source records"
                                })
                            }
                            profileImportSourceSearchLoadMoreError?.let { message ->
                                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        } else if (profileImportSourceSearchResults == null && profileImportSourcesHasMore) {
                            TextButton(
                                onClick = {
                                    val requestedContactId = person.contactId
                                    val offset = profileImportSources.size
                                    if (!profileImportSourcesLoadingMore) scope.launch {
                                        profileImportSourcesLoadingMore = true
                                        val nextPage = runCatchingCancellable {
                                            DatabaseAccess.scope.withAccess {
                                                LocalDatabase.get(context).archiveDao().contactImportSources(
                                                    requestedContactId,
                                                    PROFILE_IMPORT_SOURCE_PAGE_SIZE + 1,
                                                    offset
                                                )
                                            }
                                        }.getOrDefault(emptyList())
                                        if (viewingProfile?.contactId == requestedContactId) {
                                            profileImportSources = profileImportSources + nextPage.take(PROFILE_IMPORT_SOURCE_PAGE_SIZE)
                                            profileImportSourcesHasMore = nextPage.size > PROFILE_IMPORT_SOURCE_PAGE_SIZE
                                            profileImportSourcesLoadingMore = false
                                        }
                                    }
                                },
                                enabled = !profileImportSourcesLoadingMore
                            ) {
                                Text(if (profileImportSourcesLoadingMore) "Loading more sources…" else "Load more source records")
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("Communication patterns", style = MaterialTheme.typography.titleSmall)
                    when {
                        communicationPatternsLoading -> Text(communicationPatternsProgress.ifBlank { "Calculating descriptive message statistics…" }, style = MaterialTheme.typography.bodySmall)
                        communicationPatterns == null || communicationPatterns?.personMessageCount == 0 -> Text("Import and link messages from this person to see communication patterns.", style = MaterialTheme.typography.bodySmall)
                        else -> {
                            val pattern = communicationPatterns!!
                            Text(
                                "${pattern.personMessageCount} incoming messages · ${pattern.userMessageCount} of your replies",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ProfileStat("Avg. words", pattern.averagePersonWords.toString(), Modifier.weight(1f))
                                ProfileStat("Questions", "${pattern.personQuestionPercent}%", Modifier.weight(1f))
                                ProfileStat("Emoji use", "${pattern.personEmojiPercent}%", Modifier.weight(1f))
                            }
                            Text("These are message statistics, not conclusions about personality or feelings.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (communicationPatternExamples.isNotEmpty()) {
                                Text("Recent examples", style = MaterialTheme.typography.labelLarge)
                                communicationPatternExamples.take(2).forEach { example ->
                                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
                                        Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(example.receivedAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(example.body, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("Relationship context", style = MaterialTheme.typography.titleSmall)
                    if (connectedPeople.isEmpty()) {
                        Text("No relationships with other saved people have been manually confirmed. Shared group chats alone are not treated as proof of a relationship.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        connectedPeople.forEach { (other, link) ->
                            val sharedConversations = linked.map { it.conversationKey }.toSet()
                                .intersect(candidates.filter { it.linkedContactId == other.contactId }.map { it.conversationKey }.toSet())
                            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
                                Column(Modifier.fillMaxWidth().padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("${person.displayName} ↔ ${other.displayName}", style = MaterialTheme.typography.labelLarge)
                                    TextButton(
                                        onClick = {
                                            profileNavigationStack = pushProfileNavigationTarget(profileNavigationStack, person.contactId)
                                            viewingProfile = other
                                        },
                                        modifier = Modifier.align(Alignment.Start)
                                    ) { Text("Open ${other.displayName}'s profile") }
                                    Text("User-confirmed: ${link.relationshipLabel}", style = MaterialTheme.typography.bodySmall)
                                    if (link.note.isNotBlank()) Text("Your note: ${link.note}", style = MaterialTheme.typography.bodySmall)
                                    if (sharedConversations.isNotEmpty()) {
                                        val labels = candidates.filter { it.conversationKey in sharedConversations }.map { it.conversationLabel }.distinct()
                                        Text("Both have linked sender labels in: ${labels.joinToString()}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text("Conversation overlap is context only; it does not establish closeness or relationship type.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("Local AI memory and evidence", style = MaterialTheme.typography.titleSmall)
                    Text("Evidence-backed topics, preferences and plans are kept separate from your confirmed notes. New or changed observations wait for your review.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProfileStat("Observations", profileInsights.size.toString(), Modifier.weight(1f))
                        ProfileStat("Evidence", profileEvidence.values.sumOf { it.size }.toString(), Modifier.weight(1f))
                        ProfileStat("Pending review", pendingProfileUpdates.size.toString(), Modifier.weight(1f))
                    }
                    Text("Deterministic observations scan the complete linked incoming history while retaining bounded recent evidence previews. Evidence is kept separate from your corrections; review source messages before relying on an observation.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(
                        onClick = {
                            scope.launch {
                                analysingProfile = true
                                analysisStatus = "Analysing linked messages on this device…"
                                val result = runCatching {
                                    val now = System.currentTimeMillis()
                                    // Keep a bounded recent sample for optional local-model proposals.
                                    val messages = DatabaseAccess.scope.withAccess {
                                        LocalDatabase.get(context).archiveDao()
                                            .incomingMessagesForContactAnalysis(person.contactId, 500)
                                    }
                                    // Deterministic recurring-topic analysis traverses the complete linked
                                    // incoming history in stable keyset pages, retaining only bounded evidence.
                                    val accumulator = LocalPersonInsightAnalyzer.newAccumulator(person.contactId, now)
                                    var beforeReceivedAt: Long? = null
                                    var beforeMessageId: Long? = null
                                    var processedMessages = 0
                                    while (true) {
                                        val page = DatabaseAccess.scope.withAccess {
                                            LocalDatabase.get(context).archiveDao()
                                                .incomingMessagesForContactAnalysisPage(
                                                    person.contactId, 250, beforeReceivedAt, beforeMessageId
                                                )
                                        }
                                        if (page.isEmpty()) break
                                        accumulator.addPage(page)
                                        processedMessages += page.size
                                        val oldest = page.last()
                                        beforeReceivedAt = oldest.receivedAt
                                        beforeMessageId = oldest.id
                                        analysisStatus = "Analysed " + processedMessages + " linked incoming messages…"
                                        if (page.size < 250) break
                                    }
                                    // CPU-bound aggregation runs after releasing every database lease.
                                    val deterministicDrafts = accumulator.finish()
                                    val existingCardInsights = DatabaseAccess.scope.withAccess {
                                        LocalDatabase.get(context).archiveDao().promptInsightsForContact(person.contactId)
                                    }
                                    val modelDrafts = if (localModelState.ready) {
                                        var modelResponse = ""
                                        try {
                                            localModelRuntime.resetConversation()
                                            localModelRuntime.generate(
                                                LocalModelPromptBuilder.buildPersonMemoryPrompt(person.displayName, messages, existingCardInsights)
                                            )
                                            modelResponse = localModelRuntime.state.value.response
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            // Keep deterministic evidence-backed analysis available if inference fails.
                                        } finally {
                                            try {
                                                localModelRuntime.resetConversation()
                                            } catch (_: Exception) {
                                                // A failed reset must not discard already validated archive evidence.
                                            }
                                        }
                                        LocalPersonInsightAnalyzer.parseModelObservations(
                                            person.contactId, messages, modelResponse, now
                                        )
                                    } else emptyList()
                                    val drafts = (deterministicDrafts + modelDrafts).distinctBy { it.insight.insightId }
                                    DatabaseAccess.scope.withAccess {
                                        val db = LocalDatabase.get(context)
                                        val archive = db.archiveDao()
                                        drafts.forEach { draft ->
                                            archive.rememberObservedPersonInsight(
                                                draft.insight.copy(status = "active", origin = "observed"),
                                                draft.evidence
                                            )
                                        }
                                        val saved = archive.activePersonInsights(person.contactId)
                                        val evidence = saved.associate { it.insightId to archive.evidenceForInsight(it.insightId) }
                                        val ids = evidence.values.flatten().map { it.messageId }.distinct()
                                        val evidenceMessages = if (ids.isEmpty()) emptyList() else db.messageDao().historyMessagePreviewsByIds(ids)
                                        val updates = archive.pendingUpdatesForContact(person.contactId)
                                        val updateEvidence = updates.associate { update -> update.insightId to archive.pendingUpdateEvidence(update.insightId) }
                                        val updateIds = updateEvidence.values.flatten().map { it.messageId }.distinct()
                                        val updateMessages = if (updateIds.isEmpty()) emptyList() else db.messageDao().historyMessagePreviewsByIds(updateIds)
                                        Triple(saved, evidence, Triple(evidenceMessages.associateBy { it.id }, updates, updateEvidence to updateMessages.associateBy { it.id }))
                                    }
                                }
                                result.onSuccess { data ->
                                    profileInsights = data.first
                                    profileEvidence = data.second
                                    profileEvidenceMessages = data.third.first
                                    pendingProfileUpdates = data.third.second
                                    pendingUpdateEvidence = data.third.third.first
                                    pendingUpdateMessages = data.third.third.second
                                    val evidenceCount = data.second.values.sumOf { it.size }
                                    analysisStatus = if (data.first.isEmpty()) "No recurring topics met the minimum evidence threshold yet. At least three separate matching messages are required." else "Updated " + data.first.size + " observation(s) from " + evidenceCount + " supporting message(s)." + (if (localModelState.ready) " Local AI candidates were checked against source messages." else " Load your local model to enable language-model observations.") + (if (data.third.second.isNotEmpty()) " · ${data.third.second.size} update(s) await your review." else "")
                                }.onFailure { error ->
                                    analysisStatus = error.message ?: "Could not analyse linked messages."
                                }
                                analysingProfile = false
                            }
                        },
                        enabled = !analysingProfile && !profileInsightsLoading && linked.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (analysingProfile) "Analysing…" else if (localModelState.ready) "Update People card with local AI" else "Update People card from linked messages") }
                    if (analysisStatus.isNotBlank()) Text(analysisStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (insightReviewStatus.isNotBlank()) Text(insightReviewStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    when {
                        profileInsightsLoading -> Text("Loading saved local insights…", style = MaterialTheme.typography.bodySmall)
                        profileInsights.isEmpty() -> Text(
                            "No local observations have been generated for this person yet. PhoenixOS shows an observation only when it can attach supporting imported-message evidence.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        else -> profileInsights.forEach { insight ->
                            val evidence = profileEvidence[insight.insightId].orEmpty()
                            val evidenceExpanded = insight.insightId in expandedInsightEvidenceIds
                            val visibleEvidence = if (evidenceExpanded) evidence else evidence.take(3)
                            val sourceNames = evidence.mapNotNull { item -> candidates.firstOrNull { it.conversationKey == item.conversationKey }?.conversationLabel }.distinct()
                            Surface(modifier = Modifier.fillMaxWidth().animateContentSize(), color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(insight.category, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                        Text(PersonInsightReviewPolicy.evidenceFrequencyLabel(insight.origin, insight.confidence), style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(insight.statement, style = MaterialTheme.typography.bodyMedium)
                                    val provenanceLabel = when (insight.origin) {
                                        "user_confirmed" -> "USER CONFIRMED"
                                        "observed" -> "OBSERVED PATTERN"
                                        else -> "UNVERIFIED HYPOTHESIS"
                                    }
                                    val provenanceColor = when (insight.origin) {
                                        "user_confirmed" -> MaterialTheme.colorScheme.primaryContainer
                                        "observed" -> MaterialTheme.colorScheme.secondaryContainer
                                        else -> MaterialTheme.colorScheme.tertiaryContainer
                                    }
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = provenanceColor.copy(alpha = 0.78f)
                                    ) {
                                        Text(
                                            provenanceLabel,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        "${evidence.size} supporting message(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (insight.origin == "user_confirmed" && evidence.isEmpty()) {
                                        Text("The previous supporting messages remain in version history; they are not presented as evidence for your revised wording.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (sourceNames.isNotEmpty()) Text("Sources: ${sourceNames.joinToString()}", style = MaterialTheme.typography.bodySmall)
                                    if (evidence.isNotEmpty()) {
                                        Text(
                                            if (evidenceExpanded) "SUPPORTING MESSAGES" else "EVIDENCE PREVIEW",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    visibleEvidence.forEach { item ->
                                        val source = candidates.firstOrNull { it.conversationKey == item.conversationKey }?.conversationLabel ?: "Imported conversation"
                                        val excerpt = profileEvidenceMessages[item.messageId]?.displayBody
                                        Surface(modifier = Modifier.fillMaxWidth().animateContentSize(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.small) {
                                            Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(source + " · " + java.text.DateFormat.getDateInstance().format(java.util.Date(item.observedAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(excerpt ?: "Supporting message is no longer available in the archive.", style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                    if (evidence.size > 3) {
                                        TextButton(
                                            onClick = {
                                                expandedInsightEvidenceIds = if (evidenceExpanded) {
                                                    expandedInsightEvidenceIds - insight.insightId
                                                } else {
                                                    expandedInsightEvidenceIds + insight.insightId
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                if (evidenceExpanded) "Show fewer evidence messages"
                                                else "Show all " + evidence.size + " evidence messages"
                                            )
                                        }
                                    }
                                    pendingProfileUpdates.firstOrNull { it.insightId == insight.insightId }?.let { update ->
                                        val proposalEvidence = pendingUpdateEvidence[update.insightId].orEmpty()
                                        val proposalEvidenceIds = proposalEvidence.map { it.messageId }.sorted()
                                        val proposalContentValid = update.proposedStatement.isNotBlank() && update.confidence.isFinite() && update.confidence in 0f..1f
                                        val proposalEvidenceComplete = proposalContentValid && proposalEvidenceIds.isNotEmpty() &&
                                            proposalEvidenceIds.all { pendingUpdateMessages.containsKey(it) } &&
                                            proposalEvidenceIds.joinToString(",") == update.fingerprint
                                        Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
                                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text("NEW UPDATE AVAILABLE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                                Text("Your confirmed version", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(insight.statement, style = MaterialTheme.typography.bodyMedium)
                                                Text("New machine observation", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(update.proposedStatement, style = MaterialTheme.typography.bodyMedium)
                                                Text("New supporting messages · ${proposalEvidence.size}", style = MaterialTheme.typography.labelSmall)
                                                if (!proposalEvidenceComplete) {
                                                    Text(
                                                        "The proposal data or supporting messages are invalid or unavailable. It cannot be accepted; keep your current version or re-import the missing source messages.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                                proposalEvidence.take(4).forEach { item ->
                                                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
                                                        Column(Modifier.fillMaxWidth().padding(7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                            Text(candidates.firstOrNull { it.conversationKey == item.conversationKey }?.conversationLabel ?: "Imported conversation", style = MaterialTheme.typography.labelSmall)
                                                            Text(pendingUpdateMessages[item.messageId]?.displayBody ?: "Supporting message is no longer available.", style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                                        }
                                                    }
                                                }
                                                Text("This is a machine-generated proposal, not a verified fact. Your correction stays in place unless you accept it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                                    TextButton(
                                                        enabled = insightReviewBusyId == null,
                                                        onClick = {
                                                            if (insightReviewBusyId != null) return@TextButton
                                                            scope.launch {
                                                                insightReviewBusyId = update.insightId
                                                                insightReviewStatus = ""
                                                                try {
                                                                    val kept = DatabaseAccess.scope.withAccess {
                                                                        LocalDatabase.get(context).archiveDao().keepCurrentInsight(update.insightId)
                                                                    }
                                                                    if (kept) {
                                                                        pendingProfileUpdates = pendingProfileUpdates.filterNot { it.insightId == update.insightId }
                                                                    } else {
                                                                        insightReviewStatus = "This proposal is no longer pending. Refresh the profile to load its current state."
                                                                    }
                                                                } catch (error: Exception) {
                                                                    if (error is CancellationException) throw error
                                                                    insightReviewStatus = error.message ?: "Could not save your review decision."
                                                                } finally {
                                                                    insightReviewBusyId = null
                                                                }
                                                            }
                                                        }
                                                    ) { Text(if (insightReviewBusyId == update.insightId) "Saving…" else "Keep current") }
                                                    TextButton(
                                                        enabled = insightReviewBusyId == null && proposalEvidenceComplete,
                                                        onClick = {
                                                            if (insightReviewBusyId != null || !proposalEvidenceComplete) return@TextButton
                                                            scope.launch {
                                                                insightReviewBusyId = update.insightId
                                                                insightReviewStatus = ""
                                                                try {
                                                                    val result = DatabaseAccess.scope.withAccess {
                                                                        val dao = LocalDatabase.get(context).archiveDao()
                                                                        val accepted = dao.acceptPendingPersonInsightUpdate(update.insightId, UUID.randomUUID().toString(), System.currentTimeMillis())
                                                                        if (!accepted) return@withAccess null
                                                                        val saved = dao.activePersonInsights(person.contactId)
                                                                        val evidence = saved.associate { it.insightId to dao.evidenceForInsight(it.insightId) }
                                                                        val ids = evidence.values.flatten().map { it.messageId }.distinct()
                                                                        val messages = if (ids.isEmpty()) emptyList() else LocalDatabase.get(context).messageDao().historyMessagePreviewsByIds(ids)
                                                                        val updates = dao.pendingUpdatesForContact(person.contactId)
                                                                        val updateEvidence = updates.associate { it.insightId to dao.pendingUpdateEvidence(it.insightId) }
                                                                        val updateIds = updateEvidence.values.flatten().map { it.messageId }.distinct()
                                                                        val updateMessages = if (updateIds.isEmpty()) emptyList() else LocalDatabase.get(context).messageDao().historyMessagePreviewsByIds(updateIds)
                                                                        Triple(saved, evidence, Triple(messages, updates, updateEvidence to updateMessages))
                                                                    }
                                                                    if (result == null) {
                                                                        insightReviewStatus = "This proposal is no longer valid. Refresh the profile before reviewing it again."
                                                                    } else {
                                                                        profileInsights = result.first
                                                                        profileEvidence = result.second
                                                                        profileEvidenceMessages = result.third.first.associateBy { it.id }
                                                                        pendingProfileUpdates = result.third.second
                                                                        pendingUpdateEvidence = result.third.third.first
                                                                        pendingUpdateMessages = result.third.third.second.associateBy { it.id }
                                                                    }
                                                                } catch (error: Exception) {
                                                                    if (error is CancellationException) throw error
                                                                    insightReviewStatus = error.message ?: "Could not accept this update."
                                                                } finally {
                                                                    insightReviewBusyId = null
                                                                }
                                                            }
                                                        }
                                                    ) { Text(if (insightReviewBusyId == update.insightId) "Saving…" else "Accept update") }
                                                }
                                            }
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            historyForInsight = insight
                                            insightHistory = emptyList()
                                            insightHistoryQuery = ""
                                            insightHistoryMessages = emptyMap()
                                            insightHistoryLoading = true
                                            insightHistoryLoadGeneration += 1
                                            val requestGeneration = insightHistoryLoadGeneration
                                            scope.launch {
                                                try {
                                                    val loaded = DatabaseAccess.scope.withAccess {
                                                        val db = LocalDatabase.get(context)
                                                        val history = db.archiveDao().personInsightHistory(insight.insightId)
                                                        val ids = history.flatMap { version ->
                                                            version.evidenceMessageIds.split(",").mapNotNull { it.toLongOrNull() }.filter { it > 0L }
                                                        }.distinct()
                                                        val messages = chunkMessageIdsForLookup(ids).flatMap { batch ->
                                                            db.messageDao().historyMessagePreviewsByIds(batch)
                                                        }
                                                        history to messages.associateBy { it.id }
                                                    }
                                                    if (isCurrentInsightHistoryRequest(insightHistoryLoadGeneration, requestGeneration, historyForInsight?.insightId, insight.insightId)) {
                                                        insightHistory = loaded.first
                                                        insightHistoryMessages = loaded.second
                                                    }
                                                } catch (error: Exception) {
                                                    if (error is CancellationException) throw error
                                                    if (isCurrentInsightHistoryRequest(insightHistoryLoadGeneration, requestGeneration, historyForInsight?.insightId, insight.insightId)) {
                                                        insightReviewStatus = error.message ?: "Could not load this insight's version history."
                                                    }
                                                } finally {
                                                    if (isCurrentInsightHistoryRequest(insightHistoryLoadGeneration, requestGeneration, historyForInsight?.insightId, insight.insightId)) insightHistoryLoading = false
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("View previous versions") }
                                    Text("Last observed · " + java.text.DateFormat.getDateInstance().format(java.util.Date(insight.lastObservedAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(enabled = insightReviewBusyId == null, onClick = { editingInsight = insight; editedInsightStatement = insight.statement }) { Text("Correct") }
                                    TextButton(
                                        enabled = insightReviewBusyId == null,
                                        onClick = {
                                            if (insightReviewBusyId != null) return@TextButton
                                            scope.launch {
                                                insightReviewBusyId = insight.insightId
                                                insightReviewStatus = ""
                                                try {
                                                    val dismissed = DatabaseAccess.scope.withAccess {
                                                        LocalDatabase.get(context).archiveDao().reviewPersonInsight(insight.insightId, "dismissed", insight.statement, System.currentTimeMillis())
                                                    }
                                                    if (dismissed) profileInsights = profileInsights.filterNot { it.insightId == insight.insightId }
                                                    else insightReviewStatus = "This observation has already changed. Refresh the profile to load its current state."
                                                } catch (error: Exception) {
                                                    if (error is CancellationException) throw error
                                                    insightReviewStatus = error.message ?: "Could not dismiss this observation."
                                                } finally {
                                                    insightReviewBusyId = null
                                                }
                                            }
                                        }
                                    ) { Text(if (insightReviewBusyId == insight.insightId) "Saving…" else "Dismiss") }
                                    TextButton(onClick = {
                                        scope.launch {
                                            DatabaseAccess.scope.withAccess { LocalDatabase.get(context).archiveDao().deletePersonInsight(insight.insightId) }
                                            profileInsights = profileInsights.filterNot { it.insightId == insight.insightId }
                                            profileEvidence = profileEvidence - insight.insightId
                                        }
                                    }) { Text("Delete") }
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("Recent conversation history", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = profileMessageQuery,
                        onValueChange = { profileMessageQuery = it; profileSearchGeneration += 1; profileSearchResults = null; profileSearchHasMore = false; profileSearchLoading = false; profileSearchLoadingMore = false },
                        label = { Text("Search all linked history") },
                        placeholder = { Text("Conversation, sender, or message text") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = profileMessageDirection == ProfileMessageDirection.ALL,
                            onClick = { profileMessageDirection = ProfileMessageDirection.ALL; profileSearchGeneration += 1; profileSearchResults = null; profileSearchHasMore = false; profileSearchLoading = false; profileSearchLoadingMore = false },
                            label = { Text("All") }
                        )
                        FilterChip(
                            selected = profileMessageDirection == ProfileMessageDirection.INCOMING,
                            onClick = { profileMessageDirection = ProfileMessageDirection.INCOMING; profileSearchGeneration += 1; profileSearchResults = null; profileSearchHasMore = false; profileSearchLoading = false; profileSearchLoadingMore = false },
                            label = { Text("Received") }
                        )
                        FilterChip(
                            selected = profileMessageDirection == ProfileMessageDirection.OUTGOING,
                            onClick = { profileMessageDirection = ProfileMessageDirection.OUTGOING; profileSearchGeneration += 1; profileSearchResults = null; profileSearchHasMore = false; profileSearchLoading = false; profileSearchLoadingMore = false },
                            label = { Text("Sent") }
                        )
                    }
                    val availablePlatforms = profileImportSources.map { it.platform.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .sorted()
                    if (availablePlatforms.isNotEmpty()) {
                        Text("Filter by imported platform", style = MaterialTheme.typography.labelMedium)
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = profilePlatformFilter == null,
                                onClick = {
                                    profilePlatformFilter = null
                                    profileSearchGeneration += 1
                                    profileSearchResults = null
                                    profileSearchHasMore = false
                                    profileSearchLoading = false
                                    profileSearchLoadingMore = false
                                },
                                label = { Text("All platforms") }
                            )
                            availablePlatforms.forEach { platform ->
                                FilterChip(
                                    selected = profilePlatformFilter.equals(platform, ignoreCase = true),
                                    onClick = {
                                        profilePlatformFilter = platform
                                        profileSearchGeneration += 1
                                        profileSearchResults = null
                                        profileSearchHasMore = false
                                        profileSearchLoading = false
                                        profileSearchLoadingMore = false
                                    },
                                    label = { Text(platform, maxLines = 1) }
                                )
                            }
                        }
                    }
                    Text(
                        "Search checks the full confirmed linked history, not just the messages currently loaded in this preview. Platform and direction filters apply before newest-first pagination.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            if (!profileSearchLoading) scope.launch {
                                val requestedContactId = person.contactId
                                val requestedQuery = escapeSqlLikeQuery(profileMessageQuery)
                                val requestedDirection = when (profileMessageDirection) {
                                    ProfileMessageDirection.ALL -> -1
                                    ProfileMessageDirection.INCOMING -> 0
                                    ProfileMessageDirection.OUTGOING -> 1
                                }
                                val requestedPlatform = profilePlatformFilter
                                val requestedGeneration = profileSearchGeneration + 1
                                profileSearchGeneration = requestedGeneration
                                profileSearchLoading = true
                                profileSearchResults = null
                                profileSearchHasMore = false
                                val result = runCatchingCancellable {
                                    DatabaseAccess.scope.withAccess {
                                        LocalDatabase.get(context).archiveDao().searchContactMessages(
                                            requestedContactId,
                                            requestedQuery,
                                            requestedDirection,
                                            PROFILE_MESSAGE_SEARCH_LIMIT + 1,
                                            null,
                                            null,
                                            requestedPlatform
                                        )
                                    }
                                }
                                if (viewingProfile?.contactId == requestedContactId && profileSearchGeneration == requestedGeneration) {
                                    result.onSuccess { rows ->
                                        val (page, hasMore) = splitContactMessageSearchPage(rows)
                                        profileSearchResults = page
                                        profileSearchHasMore = hasMore
                                    }.onFailure { status = it.message ?: "Could not search linked message history." }
                                    profileSearchLoading = false
                                }
                            }
                        },
                        enabled = !profileSearchLoading,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (profileSearchLoading) "Searching all linked history…" else "Search entire history") }
                    if (profileMessages.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (profileSearchResults != null) "${visibleProfileMessages.size} matches across linked history" else "${visibleProfileMessages.size} matches · ${profileMessages.size} loaded",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            if (profileMessageQuery.isNotBlank() || profileMessageDirection != ProfileMessageDirection.ALL || profilePlatformFilter != null) {
                                TextButton(onClick = {
                                    profileMessageQuery = ""
                                    profileMessageDirection = ProfileMessageDirection.ALL
                                    profilePlatformFilter = null
                                    profileSearchGeneration += 1
                                    profileSearchResults = null
                                    profileSearchHasMore = false
                                    profileSearchLoading = false
                                    profileSearchLoadingMore = false
                                }) { Text("Reset filters") }
                            }
                        }
                    }
                    when {
                        profileSearchLoading -> Text("Searching all linked history…", style = MaterialTheme.typography.bodySmall)
                        profileMessagesLoading -> Text("Loading recent messages…", style = MaterialTheme.typography.bodySmall)
                        profileMessages.isEmpty() -> Text("No linked message history is available yet. Link sender labels from imported chats to populate this section.", style = MaterialTheme.typography.bodySmall)
                        visibleProfileMessages.isEmpty() -> Text(if (profileSearchResults != null) "No messages in the full linked history match this search and direction." else "No loaded messages match the current filters. Search the entire history to include older messages.", style = MaterialTheme.typography.bodySmall)
                        else -> groupContactMessagePreviewsByLocalDate(visibleProfileMessages).forEach { (day, dayMessages) ->
                            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text(day, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                dayMessages.forEach { item ->
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text("${item.platform} · ${item.conversationLabel}", style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            if (item.isOutgoing) "You" else item.sender,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(item.body, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                                        Text(
                                            java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
                                                .format(java.util.Date(item.receivedAt)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (profileSearchResults != null && profileSearchHasMore) {
                        TextButton(
                            onClick = {
                                if (!profileSearchLoadingMore) scope.launch {
                                    val requestedContactId = person.contactId
                                    val requestedGeneration = profileSearchGeneration
                                    val last = profileSearchResults?.lastOrNull()
                                    if (last != null) {
                                        val requestedQuery = escapeSqlLikeQuery(profileMessageQuery)
                                        val requestedDirection = when (profileMessageDirection) {
                                            ProfileMessageDirection.ALL -> -1
                                            ProfileMessageDirection.INCOMING -> 0
                                            ProfileMessageDirection.OUTGOING -> 1
                                        }
                                        val requestedPlatform = profilePlatformFilter
                                        profileSearchLoadingMore = true
                                        val result = runCatchingCancellable {
                                            DatabaseAccess.scope.withAccess {
                                                LocalDatabase.get(context).archiveDao().searchContactMessages(
                                                    requestedContactId,
                                                    requestedQuery,
                                                    requestedDirection,
                                                    PROFILE_MESSAGE_SEARCH_LIMIT + 1,
                                                    last.receivedAt,
                                                    last.messageId,
                                                    requestedPlatform
                                                )
                                            }
                                        }
                                        if (viewingProfile?.contactId == requestedContactId && profileSearchGeneration == requestedGeneration) {
                                            result.onSuccess { rows ->
                                                val (page, hasMore) = splitContactMessageSearchPage(rows)
                                                profileSearchResults = appendContactMessagePage(profileSearchResults.orEmpty(), page)
                                                profileSearchHasMore = hasMore
                                            }.onFailure { status = it.message ?: "Could not load more search results." }
                                            profileSearchLoadingMore = false
                                        }
                                    }
                                }
                            },
                            enabled = !profileSearchLoadingMore,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (profileSearchLoadingMore) "Loading more matches…" else "Load more matches") }
                    }
                    if (profileMessagesHasMore && profileSearchResults == null) {
                        TextButton(
                            onClick = {
                                if (!profileMessagesLoadingMore) scope.launch {
                                    val requestedContactId = person.contactId
                                    val requestedGeneration = profileMessagesLoadGeneration
                                    profileMessagesLoadingMore = true
                                    val result = runCatchingCancellable {
                                        val last = profileMessages.lastOrNull()
                                        DatabaseAccess.scope.withAccess {
                                            LocalDatabase.get(context).archiveDao().contactMessagesPage(
                                                requestedContactId,
                                                PROFILE_MESSAGE_PAGE_SIZE + 1,
                                                last?.receivedAt,
                                                last?.messageId
                                            )
                                        }
                                    }
                                    if (isCurrentProfileMessagePageRequest(profileMessagesLoadGeneration, requestedGeneration, viewingProfile?.contactId, requestedContactId)) {
                                        result.onSuccess { nextRows ->
                                            val page = splitContactMessagePage(nextRows, PROFILE_MESSAGE_PAGE_SIZE)
                                            profileMessages = appendContactMessagePage(profileMessages, page.messages)
                                            profileMessagesHasMore = page.hasMore
                                        }.onFailure {
                                            status = "Could not load older messages. Please try again."
                                        }
                                        profileMessagesLoadingMore = false
                                    }
                                }
                            },
                            enabled = !profileMessagesLoadingMore,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (profileMessagesLoadingMore) "Loading older messages…" else "Load older messages") }
                    }
                    HorizontalDivider()
                    Text("Identity is based only on sender labels you explicitly linked. Message totals are from imported archives; they do not indicate relationship strength.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewingProfile = null; profileNavigationStack = emptyList() }) { Text("Done") }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewingProfile = null
                    profileNavigationStack = emptyList()
                    avatarEditing = person
                }) { Text("Change avatar") }
            }
        )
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
                                val previousContactId = DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao().changeParticipantContactLinkAndRefresh(
                                        ParticipantContactLink(candidate.conversationKey, candidate.senderLabel, person.contactId, System.currentTimeMillis()),
                                        System.currentTimeMillis()
                                    )
                                }
                                previousContactId?.takeIf { it != person.contactId }?.let {
                                    PersonInsightAnalysisWorkQueue.drain(context.applicationContext)
                                }
                                PersonInsightAnalysisWorkQueue.enqueueContactAndDrain(
                                    context.applicationContext, person.contactId
                                )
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
                    DatabaseAccess.scope.withAccess { LocalDatabase.get(context).archiveDao().renameContact(person.contactId, editName.trim(), System.currentTimeMillis()) }
                    editing = null
                    refresh()
                }
            }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }


    avatarEditing?.let { person ->
        val choices = listOf(
            "phoenix" to "🪽", "sun" to "☀️", "moon" to "🌙",
            "star" to "⭐", "leaf" to "🌿", "wave" to "🌊",
            "fox" to "🦊", "cat" to "🐈", "owl" to "🦉",
            "bear" to "🐻", "flower" to "🌸", "comet" to "☄️"
        )
        AlertDialog(
            onDismissRequest = { avatarEditing = null },
            title = { Text("Choose an avatar") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Choose an offline placeholder. Your selection is stored only in the encrypted local profile.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    choices.chunked(3).forEach { row ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            row.forEach { (key, glyph) ->
                                FilterChip(
                                    selected = person.avatarKey == key,
                                    onClick = {
                                        scope.launch {
                                            DatabaseAccess.scope.withAccess {
                                                LocalDatabase.get(context).archiveDao()
                                                    .updateContactAvatar(person.contactId, key, System.currentTimeMillis())
                                            }
                                            avatarEditing = null
                                            status = "Avatar updated."
                                            refresh()
                                        }
                                    },
                                    label = {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(glyph, style = MaterialTheme.typography.titleLarge)
                                            Text(key.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall)
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (person.avatarKey != "phoenix") {
                        TextButton(onClick = {
                            scope.launch {
                                DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao()
                                        .updateContactAvatar(person.contactId, "phoenix", System.currentTimeMillis())
                                }
                                avatarEditing = null
                                status = "Avatar reset to the default phoenix."
                                refresh()
                            }
                        }) { Text("Reset to default") }
                    }
                    TextButton(onClick = { avatarEditing = null }) { Text("Close") }
                }
            }
        )
    }

    editingInsight?.let { insight ->
        AlertDialog(
            onDismissRequest = { editingInsight = null },
            title = { Text("Correct observation") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Edit the wording to reflect what you believe the messages actually support. Saving marks this as user-confirmed.")
                    OutlinedTextField(
                        value = editedInsightStatement,
                        onValueChange = { editedInsightStatement = it },
                        label = { Text("Observation") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = editedInsightStatement.isNotBlank() && editedInsightStatement.trim() != insight.statement.trim() && insightReviewBusyId == null,
                    onClick = {
                        val corrected = editedInsightStatement.trim()
                        scope.launch {
                            if (insightReviewBusyId != null) return@launch
                            insightReviewBusyId = insight.insightId
                            insightReviewStatus = ""
                            try {
                                val confirmed = DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao().confirmPersonInsight(insight.insightId, corrected, UUID.randomUUID().toString(), System.currentTimeMillis())
                                }
                                if (confirmed) {
                                    profileInsights = profileInsights.map {
                                        if (it.insightId == insight.insightId) it.copy(statement = corrected, origin = "user_confirmed", updatedAt = System.currentTimeMillis()) else it
                                    }
                                    pendingProfileUpdates = pendingProfileUpdates.filterNot { it.insightId == insight.insightId }
                                    pendingUpdateEvidence = pendingUpdateEvidence - insight.insightId
                                    pendingUpdateMessages = pendingUpdateMessages.filterKeys { messageId ->
                                        profileInsights.filter { it.insightId != insight.insightId }.any { profileEvidence[it.insightId].orEmpty().any { evidence -> evidence.messageId == messageId } }
                                    }
                                    val remainingEvidenceIds = profileEvidence.filterKeys { it != insight.insightId }.values.flatten().map { it.messageId }.toSet()
                                    profileEvidence = profileEvidence + (insight.insightId to emptyList())
                                    profileEvidenceMessages = profileEvidenceMessages.filterKeys { it in remainingEvidenceIds }
                                    editingInsight = null
                                } else {
                                    insightReviewStatus = "This observation is no longer active. Refresh the profile before correcting it."
                                }
                            } catch (error: Exception) {
                                if (error is CancellationException) throw error
                                insightReviewStatus = error.message ?: "Could not save this correction."
                            } finally {
                                insightReviewBusyId = null
                            }
                        }
                    }
                ) { Text("Save correction") }
            },
            dismissButton = { TextButton(onClick = { editingInsight = null }) { Text("Cancel") } }
        )
    }

    historyForInsight?.let { insight ->
        AlertDialog(
            onDismissRequest = { insightHistoryLoadGeneration += 1; insightHistoryLoading = false; historyForInsight = null; insightHistory = emptyList(); insightHistoryQuery = ""; insightHistoryMessages = emptyMap() },
            title = { Text("Previous versions · ${insight.category}") },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!insightHistoryLoading && insightHistory.isNotEmpty()) {
                        val matchingVersionCount = PersonInsightReviewPolicy.filterHistoryVersions(insightHistory, insightHistoryQuery, insightHistoryMessages).size
                        OutlinedTextField(
                            value = insightHistoryQuery,
                            onValueChange = { insightHistoryQuery = it },
                            label = { Text("Search wording, source text, sender, chat, source ID, confidence, origin, or status") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "$matchingVersionCount of ${insightHistory.size} versions",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            if (insightHistoryQuery.isNotEmpty()) {
                                TextButton(onClick = { insightHistoryQuery = "" }) { Text("Clear search") }
                            }
                        }
                    }
                    when {
                        insightHistoryLoading -> Text("Loading local version history…", style = MaterialTheme.typography.bodySmall)
                        insightHistory.isEmpty() -> Text("No earlier accepted versions have been archived yet. A version is saved here when you accept a machine-generated update or save a correction.", style = MaterialTheme.typography.bodySmall)
                        else -> {
                            val visibleHistory = PersonInsightReviewPolicy.filterHistoryVersions(insightHistory, insightHistoryQuery)
                            if (visibleHistory.isEmpty()) Text("No previous version matches this search.", style = MaterialTheme.typography.bodySmall)
                            visibleHistory.forEach { version ->
                            val rawEvidenceIds = version.evidenceMessageIds.split(",").filter { it.isNotBlank() }
                            val evidenceIds = rawEvidenceIds.mapNotNull { it.toLongOrNull() }
                            val evidenceValid = rawEvidenceIds.isNotEmpty() &&
                                evidenceIds.size == rawEvidenceIds.size &&
                                evidenceIds.all { it > 0L } &&
                                evidenceIds.distinct().size == evidenceIds.size
                            val historyContentValid = version.status == "active" && version.statement.isNotBlank() &&
                                version.confidence.isFinite() && version.confidence in 0f..1f
                            val availableEvidenceCount = evidenceIds.count { insightHistoryMessages.containsKey(it) }
                            val missingEvidenceCount = if (evidenceValid) evidenceIds.size - availableEvidenceCount else rawEvidenceIds.size
                            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Archived · " + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(version.archivedAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(version.statement, style = MaterialTheme.typography.bodyMedium)
                                    Text("Previous status: ${version.status}", style = MaterialTheme.typography.labelSmall)
                                    Text(PersonInsightReviewPolicy.evidenceFrequencyLabel(version.origin, version.confidence), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        if (evidenceValid) "Evidence · $availableEvidenceCount available · $missingEvidenceCount unavailable" else "Evidence references are missing or malformed",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (evidenceValid && missingEvidenceCount == 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                                    )
                                    if (evidenceValid) {
                                        evidenceIds.take(2).forEach { messageId ->
                                            insightHistoryMessages[messageId]?.let { message ->
                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(
                                                        "Source · " + java.text.DateFormat.getDateInstance().format(java.util.Date(message.receivedAt)) + " · " + message.sender + " · " + (message.conversationLabel?.takeIf { it.isNotBlank() } ?: message.conversationKey),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(message.displayBody, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    }
                                    TextButton(
                                        enabled = insightReviewBusyId == null && !insightHistoryLoading && historyContentValid && evidenceValid && missingEvidenceCount == 0,
                                        onClick = {
                                            if (insightReviewBusyId != null) return@TextButton
                                            scope.launch {
                                                insightReviewBusyId = insight.insightId
                                                insightReviewStatus = ""
                                                try {
                                                    val restored = DatabaseAccess.scope.withAccess {
                                                        val db = LocalDatabase.get(context)
                                                        val dao = db.archiveDao()
                                                        val changed = dao.restorePersonInsightHistory(
                                                            insight.insightId, version.historyId, UUID.randomUUID().toString(), System.currentTimeMillis()
                                                        )
                                                        if (!changed) null else {
                                                            val saved = dao.personInsight(insight.insightId)
                                                            val evidence = dao.evidenceForInsight(insight.insightId)
                                                            val ids = evidence.map { it.messageId }.distinct()
                                                            val messages = if (ids.isEmpty()) emptyList() else db.messageDao().historyMessagePreviewsByIds(ids)
                                                            Triple(saved, evidence, messages)
                                                        }
                                                    }
                                                    if (restored == null || restored.first == null) {
                                                        insightReviewStatus = "This version cannot be restored because one or more original supporting messages are no longer available."
                                                    } else {
                                                        profileInsights = profileInsights.map { if (it.insightId == insight.insightId) restored.first!! else it }
                                                        profileEvidence = profileEvidence + (insight.insightId to restored.second)
                                                        profileEvidenceMessages = profileEvidenceMessages + restored.third.associateBy { it.id }
                                                        pendingProfileUpdates = pendingProfileUpdates.filterNot { it.insightId == insight.insightId }
                                                        pendingUpdateEvidence = pendingUpdateEvidence - insight.insightId
                                                        historyForInsight = null
                                                        insightHistory = emptyList()
                                                        insightReviewStatus = "Previous version restored. The version it replaced was saved in history."
                                                    }
                                                } catch (error: Exception) {
                                                    if (error is CancellationException) throw error
                                                    insightReviewStatus = error.message ?: "Could not restore this version."
                                                } finally {
                                                    insightReviewBusyId = null
                                                }
                                            }
                                        }
                                    ) { Text("Restore this version") }
                                }
                            }
                        }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { insightHistoryLoadGeneration += 1; insightHistoryLoading = false; historyForInsight = null; insightHistory = emptyList(); insightHistoryQuery = ""; insightHistoryMessages = emptyMap() }) { Text("Done") }
            }
        )
    }

    deleting?.let { person ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${person.displayName}?") },
            text = { Text("This removes this person and all confirmed sender-label links. Imported conversations and messages remain untouched.") },
            confirmButton = { TextButton(onClick = {
                scope.launch {
                    DatabaseAccess.scope.withAccess {
                        val dao = LocalDatabase.get(context).archiveDao()
                        dao.deleteLocalAiChatSession("person:${person.contactId}")
                        dao.deletePersonInsightAnalysisWork(person.contactId)
                        dao.deletePersonModelInsightWork(person.contactId)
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
private fun AvatarBadge(key: String, description: String = "Person avatar") {
    val glyph = when (key) {
        "sun" -> "☀️"; "moon" -> "🌙"; "star" -> "⭐"; "leaf" -> "🌿"
        "wave" -> "🌊"; "fox" -> "🦊"; "cat" -> "🐈"; "owl" -> "🦉"
        "bear" -> "🐻"; "flower" -> "🌸"; "comet" -> "☄️"; else -> "🪽"
    }
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
        Text(
            glyph,
            modifier = Modifier.padding(8.dp).semantics { contentDescription = description },
            style = MaterialTheme.typography.headlineSmall
        )
    }
}

@Composable
private fun ProfileStat(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth().animateContentSize(), color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}
