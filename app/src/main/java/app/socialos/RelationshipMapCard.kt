package app.socialos

import androidx.compose.foundation.layout.Box

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.socialos.data.ContactIdentity
import app.socialos.data.RelationshipLink
import app.socialos.data.RelationshipSuggestionWithPeople
import app.socialos.data.RelationshipSuggestionEvidencePreview
import kotlinx.coroutines.CancellationException
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.sin

internal fun normalizedRelationshipPair(firstId: String, secondId: String): Pair<String, String>? {
    if (firstId.isBlank() || secondId.isBlank() || firstId == secondId) return null
    return if (firstId <= secondId) firstId to secondId else secondId to firstId
}

internal fun confirmedRelationshipCountForPerson(
    personId: String,
    links: List<RelationshipLink>
): Int {
    if (personId.isBlank()) return 0
    return links.count { link ->
        normalizedRelationshipPair(link.personAId, link.personBId) != null &&
            (link.personAId == personId || link.personBId == personId)
    }
}

internal fun relationshipPairDuplicateCounts(
    links: List<RelationshipLink>
): Map<Pair<String, String>, Int> {
    return links.mapNotNull { normalizedRelationshipPair(it.personAId, it.personBId) }
        .groupingBy { it }
        .eachCount()
        .filterValues { it > 1 }
}

internal fun relationshipMapDisplayLinks(links: List<RelationshipLink>): List<RelationshipLink> {
    return links.mapNotNull { link ->
        normalizedRelationshipPair(link.personAId, link.personBId)?.let { it to link }
    }.distinctBy { it.first }.map { it.second }
}

/** Counts distinct, well-formed links whose two endpoint identities still exist. */
internal fun relationshipMapConfirmedConnectionCount(
    people: List<ContactIdentity>,
    links: List<RelationshipLink>
): Int {
    val knownIds = people.map { it.contactId }.toSet()
    return relationshipMapDisplayLinks(links).count { link ->
        link.personAId in knownIds && link.personBId in knownIds
    }
}

/** Counts otherwise well-formed records that point to a missing person identity. */
internal fun relationshipMapMissingEndpointCount(
    people: List<ContactIdentity>,
    links: List<RelationshipLink>
): Int {
    val knownIds = people.map { it.contactId }.toSet()
    return links.count { link ->
        normalizedRelationshipPair(link.personAId, link.personBId) != null &&
            (link.personAId !in knownIds || link.personBId !in knownIds)
    }
}

internal data class RelationshipMapNeighbour(
    val person: ContactIdentity,
    val relationship: RelationshipLink
)

internal fun relationshipMapNeighbours(
    personId: String,
    people: List<ContactIdentity>,
    links: List<RelationshipLink>
): List<RelationshipMapNeighbour> {
    if (personId.isBlank()) return emptyList()
    val peopleById = people.associateBy { it.contactId }
    return relationshipMapDisplayLinks(links).mapNotNull { link ->
        val neighbourId = when (personId) {
            link.personAId -> link.personBId
            link.personBId -> link.personAId
            else -> return@mapNotNull null
        }
        peopleById[neighbourId]?.let { RelationshipMapNeighbour(it, link) }
    }.sortedBy { it.person.displayName.lowercase(Locale.ROOT) }
}

internal fun relationshipMapOffPageConnectionCount(
    visiblePeople: List<ContactIdentity>,
    links: List<RelationshipLink>,
    relationshipType: String = "All"
): Int {
    val visibleIds = visiblePeople.map { it.contactId }.toSet()
    if (visibleIds.isEmpty()) return 0
    val filteredLinks = if (relationshipType == "All") links else links.filter {
        it.relationshipLabel.equals(relationshipType, ignoreCase = true)
    }
    return relationshipMapDisplayLinks(filteredLinks).count { link ->
        (link.personAId in visibleIds) xor (link.personBId in visibleIds)
    }
}


internal fun relationshipMapPageForContact(
    people: List<ContactIdentity>,
    contactId: String,
    pageSize: Int = 18
): Int? {
    if (contactId.isBlank() || pageSize <= 0) return null
    val index = people.indexOfFirst { it.contactId == contactId }
    return if (index >= 0) index / pageSize else null
}

internal data class RelationshipMapProjection(
    val people: List<ContactIdentity>,
    val links: List<RelationshipLink>
)

internal fun relationshipMapProjection(
    people: List<ContactIdentity>,
    links: List<RelationshipLink>,
    query: String,
    relationshipType: String,
    maxNodes: Int = 18,
    startIndex: Int = 0
): RelationshipMapProjection {
    val filteredLinks = if (relationshipType == "All") links else links.filter {
        it.relationshipLabel.equals(relationshipType, ignoreCase = true)
    }
    val candidatePeople = if (query.isBlank()) {
        if (relationshipType == "All") people
        else {
            val connectedIds = filteredLinks.flatMap { listOf(it.personAId, it.personBId) }.toSet()
            people.filter { it.contactId in connectedIds }
        }
    } else {
        relationshipMapVisiblePeople(people, filteredLinks, query, maxNodes = people.size.coerceAtLeast(1))
    }
    val visiblePeople = candidatePeople.drop(startIndex.coerceAtLeast(0)).take(maxNodes)
    val visibleIds = visiblePeople.map { it.contactId }.toSet()
    return RelationshipMapProjection(
        visiblePeople,
        filteredLinks.filter { it.personAId in visibleIds && it.personBId in visibleIds }
    )
}

internal fun invalidRelationshipRecordCount(links: List<RelationshipLink>): Int {
    return links.count { normalizedRelationshipPair(it.personAId, it.personBId) == null }
}

internal fun hasRelationshipPairConflict(
    links: List<RelationshipLink>,
    editingLink: RelationshipLink?,
    firstId: String,
    secondId: String
): Boolean {
    val proposedPair = normalizedRelationshipPair(firstId, secondId) ?: return false
    return links.any { existing ->
        val isEditedRecord = editingLink != null &&
            existing.personAId == editingLink.personAId &&
            existing.personBId == editingLink.personBId
        !isEditedRecord && normalizedRelationshipPair(existing.personAId, existing.personBId) == proposedPair
    }
}

/**
 * Keeps search results and their directly confirmed neighbours together in the map.
 * A blank query preserves the existing bounded first-page view.
 */
internal fun relationshipMapVisiblePeople(
    people: List<ContactIdentity>,
    links: List<RelationshipLink>,
    query: String,
    maxNodes: Int = 18
): List<ContactIdentity> {
    if (maxNodes <= 0) return emptyList()
    if (query.isBlank()) return people.take(maxNodes)
    val matching = people.filter { it.displayName.contains(query.trim(), ignoreCase = true) }
    val matchingIds = matching.map { it.contactId }.toSet()
    val relatedIds = links.asSequence()
        .filter { it.personAId in matchingIds || it.personBId in matchingIds }
        .flatMap { sequenceOf(it.personAId, it.personBId) }
        .toSet()
    return (matching + people.filter { it.contactId in relatedIds && it.contactId !in matchingIds })
        .distinctBy { it.contactId }
        .take(maxNodes)
}

internal fun transformRelationshipMapPoint(point: Offset, center: Offset, zoom: Float, pan: Offset): Offset {
    val scale = zoom.coerceIn(0.65f, 3f)
    return Offset(
        center.x + (point.x - center.x) * scale + pan.x,
        center.y + (point.y - center.y) * scale + pan.y
    )
}

internal fun relationshipMapNodeEmphasis(
    personId: String,
    selectedPersonId: String?,
    links: List<RelationshipLink>
): Float {
    if (selectedPersonId.isNullOrBlank()) return 1f
    if (personId == selectedPersonId) return 1f
    return if (links.any { link ->
        (link.personAId == selectedPersonId && link.personBId == personId) ||
            (link.personBId == selectedPersonId && link.personAId == personId)
    }) 1f else 0.28f
}

internal fun relationshipMapLinkEmphasis(
    link: RelationshipLink,
    selectedPersonId: String?
): Float = if (
    selectedPersonId.isNullOrBlank() ||
    link.personAId == selectedPersonId ||
    link.personBId == selectedPersonId
) 1f else 0.16f

internal fun relationshipMapAccessibilityDescription(
    people: List<ContactIdentity>,
    links: List<RelationshipLink>,
    selectedPersonId: String?
): String {
    val confirmedCount = relationshipMapConfirmedConnectionCount(people, links)
    val selectedName = people.firstOrNull { it.contactId == selectedPersonId }?.displayName
    val selection = selectedName?.let { name -> name + " is selected and shown at the centre." } ?: "No person is selected. You are at the centre; select a person to focus the map on them."
    return "Relationship network. " + people.size + " people and " + confirmedCount + " confirmed person-to-person connections. " + selection + " " +
        "Only connecting lines represent confirmed relationships between people; hexagonal rings are layout guides. " +
        "Use the Select a person list below to choose someone and inspect their confirmed neighbours."
}

internal fun relationshipHoneycombCoordinates(maxNodes: Int = 18): List<Pair<Int, Int>> {
    if (maxNodes <= 0) return emptyList()
    val coordinates = mutableListOf<Pair<Int, Int>>()
    val directions = listOf(
        -1 to 1, -1 to 0, 0 to -1,
        1 to -1, 1 to 0, 0 to 1
    )
    for (ring in 1..2) {
        var q = ring
        var r = 0
        directions.forEach { (dq, dr) ->
            repeat(ring) {
                coordinates += q to r
                q += dq
                r += dr
            }
        }
    }
    return coordinates.take(maxNodes.coerceAtMost(18))
}

internal fun relationshipMapFocalOrder(
    people: List<ContactIdentity>,
    selectedPersonId: String?
): List<ContactIdentity> {
    val focal = selectedPersonId?.let { id -> people.firstOrNull { it.contactId == id } }
        ?: return people
    return listOf(focal) + people.filterNot { it.contactId == focal.contactId }
}

internal fun relationshipMapHasFocalPerson(
    people: List<ContactIdentity>,
    selectedPersonId: String?
): Boolean = selectedPersonId != null && people.any { it.contactId == selectedPersonId }


private data class MapNode(val person: ContactIdentity, val point: Offset)

private fun mapNodes(
    people: List<ContactIdentity>,
    width: Float,
    height: Float,
    nodeRadius: Float,
    selectedPersonId: String?
): List<MapNode> {
    val center = Offset(width / 2f, height / 2f)
    val horizontalRoom = (width / 2f - nodeRadius - width * 0.12f).coerceAtLeast(1f)
    val verticalRoom = (height / 2f - nodeRadius - height * 0.043f).coerceAtLeast(1f)
    val spacing = min(horizontalRoom / 3.464102f, verticalRoom / 3f)
    // Keep YOU at the centre by default. When a person is selected, they take the centre
    // and the remaining visible people occupy the surrounding honeycomb.
    val hasFocalPerson = relationshipMapHasFocalPerson(people, selectedPersonId)
    val orderedPeople = if (hasFocalPerson) relationshipMapFocalOrder(people, selectedPersonId) else people
    val coordinates = if (hasFocalPerson) {
        listOf(0 to 0) + relationshipHoneycombCoordinates(17)
    } else {
        relationshipHoneycombCoordinates()
    }
    return orderedPeople.take(18).zip(coordinates).map { (person, coordinate) ->
        val (q, r) = coordinate
        val x = sqrt(3f) * (q + r / 2f) * spacing
        val y = 1.5f * r * spacing
        MapNode(person, Offset(center.x + x, center.y + y))
    }
}

private fun relationshipHexagonPath(center: Offset, radius: Float): Path = Path().apply {
    for (vertex in 0..5) {
        val angle = (-90.0 + vertex * 60.0) * Math.PI / 180.0
        val point = Offset(
            center.x + cos(angle).toFloat() * radius,
            center.y + sin(angle).toFloat() * radius
        )
        if (vertex == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
    }
    close()
}

@Composable
internal fun RelationshipMapCard(
    onOpenPerson: (String) -> Unit = {},
    initialContactId: String? = null,
    onInitialContactConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var people by remember { mutableStateOf<List<ContactIdentity>>(emptyList()) }
    var links by remember { mutableStateOf<List<RelationshipLink>>(emptyList()) }
    var pendingSuggestions by remember { mutableStateOf<List<RelationshipSuggestionWithPeople>>(emptyList()) }
    var suggestionEvidence by remember { mutableStateOf<Map<String, List<RelationshipSuggestionEvidencePreview>>>(emptyMap()) }
    var expandedSuggestionId by remember { mutableStateOf<String?>(null) }
    var deferredSuggestionIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var reviewingSuggestionId by remember { mutableStateOf<String?>(null) }
    var suggestionStatus by remember { mutableStateOf<String?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var savingLink by remember { mutableStateOf(false) }
    var editingLink by remember { mutableStateOf<RelationshipLink?>(null) }
    var firstId by remember { mutableStateOf("") }
    var secondId by remember { mutableStateOf("") }
    var relation by remember { mutableStateOf("Friend") }
    var note by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedRelationshipFilter by remember { mutableStateOf("All") }
    var displayMode by rememberSaveable { mutableStateOf("Map") }
    var mapPage by remember { mutableIntStateOf(0) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var selectedLink by remember { mutableStateOf<RelationshipLink?>(null) }
    var pendingDeleteLink by remember { mutableStateOf<RelationshipLink?>(null) }
    var removingLink by remember { mutableStateOf(false) }
    var peopleLoaded by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Connections are only added when you confirm them.") }

    suspend fun refresh() {
        val data = DatabaseAccess.scope.withAccess {
            val dao = LocalDatabase.get(context).archiveDao()
            Triple(dao.contacts(), dao.relationshipLinks(), dao.pendingRelationshipSuggestionsWithPeople())
        }
        people = data.first
        links = data.second
        pendingSuggestions = data.third
        peopleLoaded = true
        if (people.none { it.contactId == selectedId }) selectedId = null
    }
    LaunchedEffect(Unit) {
        runCatching { refresh() }.onFailure {
            peopleLoaded = true
            status = it.message ?: "Could not load relationship map."
        }
    }
    LaunchedEffect(initialContactId, people, peopleLoaded) {
        val requestedId = initialContactId ?: return@LaunchedEffect
        if (!peopleLoaded) return@LaunchedEffect
        val targetPage = relationshipMapPageForContact(people, requestedId)
        if (targetPage != null) {
            searchQuery = ""
            selectedRelationshipFilter = "All"
            mapPage = targetPage
            selectedId = requestedId
            selectedLink = null
            status = "Selected from the People profile. Confirmed connections are shown on the map."
        } else {
            status = "That person is not currently available on the relationship map."
        }
        onInitialContactConsumed()
    }

    val matchingPeople = if (searchQuery.isBlank()) people else people.filter {
        it.displayName.contains(searchQuery.trim(), ignoreCase = true)
    }
    val relationshipFilterOptions = links.map { it.relationshipLabel.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    val unpagedProjection = relationshipMapProjection(
        people,
        links,
        searchQuery,
        selectedRelationshipFilter,
        maxNodes = people.size.coerceAtLeast(1)
    )
    val mapPageCount = ((unpagedProjection.people.size + 17) / 18).coerceAtLeast(1)
    val currentMapPage = mapPage.coerceIn(0, mapPageCount - 1)
    val projection = relationshipMapProjection(
        people,
        links,
        searchQuery,
        selectedRelationshipFilter,
        maxNodes = 18,
        startIndex = currentMapPage * 18
    )
    val visiblePeople = projection.people
    val visibleLinks = projection.links
    val mapDisplayLinks = relationshipMapDisplayLinks(visibleLinks)
    val offPageConnectionCount = relationshipMapOffPageConnectionCount(
        visiblePeople,
        links,
        selectedRelationshipFilter
    )
    val duplicateRelationshipCounts = relationshipPairDuplicateCounts(links)
    val invalidRelationshipCount = invalidRelationshipRecordCount(links)
    val missingEndpointCount = relationshipMapMissingEndpointCount(people, links)
    val knownPersonIds = remember(people) { people.map { it.contactId }.toSet() }

    AuroraGlassSurface(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Relationship map", style = MaterialTheme.typography.titleMedium)
                    Text("A network built from confirmed connections", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { editingLink = null; firstId = ""; secondId = ""; relation = "Friend"; note = ""; showAdd = true }, enabled = people.size >= 2) { Text("Add link") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(Modifier.weight(1f), color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(people.size.toString(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Text("People", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Surface(Modifier.weight(1f), color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(relationshipMapConfirmedConnectionCount(people, links).toString(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Text("Confirmed links", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Surface(Modifier.weight(1f), color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val unlinkedCount = people.count { person -> relationshipMapNeighbours(person.contactId, people, links).isEmpty() }
                        Text(unlinkedCount.toString(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Text("Unlinked", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Text("Only connections you explicitly confirm appear here. Group-chat overlap is never treated as proof.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = displayMode == "Map",
                    onClick = { displayMode = "Map" },
                    label = { Text("Map") }
                )
                FilterChip(
                    selected = displayMode == "List",
                    onClick = { displayMode = "List" },
                    label = { Text("List") }
                )
            }
            Text(
                "Confirmed connections only · AI-suggested relationships are not displayed as facts.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (pendingSuggestions.isNotEmpty()) {
                RelationshipSuggestionReviewPanel(
                    suggestions = pendingSuggestions.filterNot { it.suggestion.suggestionId in deferredSuggestionIds },
                    evidence = suggestionEvidence,
                    expandedSuggestionId = expandedSuggestionId,
                    busySuggestionId = reviewingSuggestionId,
                    onToggleEvidence = { suggestionId ->
                        if (expandedSuggestionId == suggestionId) {
                            expandedSuggestionId = null
                        } else {
                            scope.launch {
                                try {
                                    val previews = DatabaseAccess.scope.withAccess {
                                        LocalDatabase.get(context).archiveDao().relationshipSuggestionEvidencePreviews(suggestionId)
                                    }
                                    suggestionEvidence = suggestionEvidence + (suggestionId to previews)
                                    expandedSuggestionId = suggestionId
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    suggestionStatus = error.message ?: "Could not load the supporting messages."
                                }
                            }
                        }
                    },
                    onConfirm = { suggestionId ->
                        scope.launch {
                            reviewingSuggestionId = suggestionId
                            try {
                                val confirmed = DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao().confirmRelationshipSuggestion(suggestionId, System.currentTimeMillis())
                                }
                                suggestionStatus = if (confirmed) {
                                    "Connection confirmed and added to the map."
                                } else {
                                    "This suggestion is no longer available to confirm. The map was not changed."
                                }
                                deferredSuggestionIds = deferredSuggestionIds - suggestionId
                                suggestionEvidence = suggestionEvidence - suggestionId
                                expandedSuggestionId = null
                                refresh()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                suggestionStatus = error.message ?: "Could not confirm this connection."
                            } finally {
                                reviewingSuggestionId = null
                            }
                        }
                    },
                    onDismiss = { suggestionId ->
                        scope.launch {
                            reviewingSuggestionId = suggestionId
                            try {
                                val dismissed = DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao().dismissRelationshipSuggestion(suggestionId, System.currentTimeMillis())
                                }
                                suggestionStatus = if (dismissed) {
                                    "Suggestion dismissed. It will not be added to your map."
                                } else {
                                    "This suggestion is no longer available."
                                }
                                suggestionEvidence = suggestionEvidence - suggestionId
                                expandedSuggestionId = null
                                refresh()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                suggestionStatus = error.message ?: "Could not dismiss this suggestion."
                            } finally {
                                reviewingSuggestionId = null
                            }
                        }
                    },
                    onNotNow = { suggestionId ->
                        deferredSuggestionIds = deferredSuggestionIds + suggestionId
                        expandedSuggestionId = null
                    }
                )
            }
            suggestionStatus?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (people.isNotEmpty()) {
                Text("Filter by confirmed relationship", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedRelationshipFilter == "All",
                            onClick = { selectedRelationshipFilter = "All"; mapPage = 0; selectedId = null; selectedLink = null },
                            label = { Text("All") }
                        )
                    }
                    items(relationshipFilterOptions, key = { it }) { relationshipType ->
                        FilterChip(
                            selected = selectedRelationshipFilter.equals(relationshipType, ignoreCase = true),
                            onClick = { selectedRelationshipFilter = relationshipType; mapPage = 0; selectedId = null; selectedLink = null },
                            label = { Text(relationshipType, maxLines = 1) }
                        )
                    }
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it; mapPage = 0; selectedId = null; selectedLink = null },
                    label = { Text("Search people") },
                    placeholder = { Text("Find a person by name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (searchQuery.isNotBlank()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${matchingPeople.size} name matches · ${visiblePeople.size} people shown",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            searchQuery = ""
                            mapPage = 0
                            selectedId = null
                            selectedLink = null
                        }) { Text("Clear search") }
                    }
                }
            }
            if (people.isEmpty()) {
                Text("Add people in People & cross-chat identity first. Your own identity is excluded from this map.")
            } else {
                AnimatedVisibility(
                    visible = searchQuery.isNotBlank() && matchingPeople.isEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("No saved person matches \"$searchQuery\".", style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { searchQuery = ""; mapPage = 0; selectedId = null; selectedLink = null }) {
                                Text("Clear search")
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = selectedRelationshipFilter != "All" && visiblePeople.isEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                    ) {
                        Text(
                            "No people have a confirmed ${selectedRelationshipFilter.lowercase()} connection yet. Try another relationship filter.",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                if (displayMode == "Map") {
                    Box(Modifier.fillMaxWidth().animateContentSize()) {
                        RelationshipNetwork(visiblePeople, mapDisplayLinks, selectedId, selectedLink, { selectedId = it; selectedLink = null }, { selectedLink = it; selectedId = null })
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        visiblePeople.forEach { person ->
                            val neighbours = relationshipMapNeighbours(person.contactId, people, links)
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = if (selectedId == person.contactId) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(person.displayName, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                if (neighbours.isEmpty()) "No confirmed connections" else "${neighbours.size} confirmed connection(s)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(
                                            onClick = { selectedId = person.contactId; selectedLink = null },
                                            modifier = Modifier.semantics {
                                                contentDescription = "Select ${person.displayName} in the relationship map"
                                            }
                                        ) {
                                            Text(if (selectedId == person.contactId) "Selected" else "Select")
                                        }
                                        TextButton(
                                            onClick = { onOpenPerson(person.contactId) },
                                            modifier = Modifier.semantics {
                                                contentDescription = "Open ${person.displayName} profile"
                                            }
                                        ) { Text("Profile") }
                                    }
                                    neighbours.forEach { neighbour ->
                                        Text(
                                            "↔ ${neighbour.person.displayName} · ${neighbour.relationship.relationshipLabel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = offPageConnectionCount > 0,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)
                    ) {
                        Text(
                            "$offPageConnectionCount confirmed connection(s) continue to people on other map pages. Search for a connected person's name to bring them into view.",
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (unpagedProjection.people.size > 18) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "People ${currentMapPage * 18 + 1}–${minOf((currentMapPage + 1) * 18, unpagedProjection.people.size)} of ${unpagedProjection.people.size}",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = { mapPage = (currentMapPage - 1).coerceAtLeast(0); selectedId = null; selectedLink = null },
                            enabled = currentMapPage > 0
                        ) { Text("Previous") }
                        TextButton(
                            onClick = { mapPage = (currentMapPage + 1).coerceAtMost(mapPageCount - 1); selectedId = null; selectedLink = null },
                            enabled = currentMapPage < mapPageCount - 1
                        ) { Text("Next") }
                    }
                }
                if (displayMode == "Map") {
                    Text("Select a person", style = MaterialTheme.typography.labelLarge)
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(visiblePeople, key = { it.contactId }) { person ->
                            FilterChip(
                                selected = selectedId == person.contactId,
                                modifier = Modifier.semantics { contentDescription = "Select ${person.displayName}" },
                                onClick = {
                                    selectedId = person.contactId
                                    selectedLink = null
                                },
                                label = { Text(person.displayName, maxLines = 1) }
                            )
                        }
                    }
                }
                if (unpagedProjection.people.size < people.size) {
                    Text(
                        if (searchQuery.isBlank()) "${unpagedProjection.people.size} people match this relationship filter."
                        else "Showing matching people and their directly confirmed contacts.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                selectedLink?.let { link ->
                    val a = people.firstOrNull { it.contactId == link.personAId }
                    val b = people.firstOrNull { it.contactId == link.personBId }
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Confirmed connection", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text((a?.displayName ?: "Unknown person") + " ↔ " + (b?.displayName ?: "Unknown person"), style = MaterialTheme.typography.titleSmall)
                            Text(link.relationshipLabel, style = MaterialTheme.typography.bodyMedium)
                            if (link.note.isNotBlank()) Text(link.note, style = MaterialTheme.typography.bodySmall)
                            Text("Added manually · " + java.text.DateFormat.getDateInstance().format(java.util.Date(link.createdAt)), style = MaterialTheme.typography.labelSmall)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = {
                                    editingLink = link
                                    firstId = link.personAId
                                    secondId = link.personBId
                                    relation = link.relationshipLabel
                                    note = link.note
                                    selectedLink = null
                                    showAdd = true
                                }) { Text("Edit details") }
                                TextButton(onClick = { pendingDeleteLink = link }) { Text("Remove") }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = { a?.let { onOpenPerson(it.contactId) } },
                                    enabled = a != null
                                ) { Text("Open " + (a?.displayName ?: "first person")) }
                                TextButton(
                                    onClick = { b?.let { onOpenPerson(it.contactId) } },
                                    enabled = b != null
                                ) { Text("Open " + (b?.displayName ?: "second person")) }
                            }
                            TextButton(onClick = { selectedLink = null }) { Text("Close details") }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = selectedId != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    selectedId?.let { id ->
                        people.firstOrNull { it.contactId == id }?.let { person ->
                            val neighbours = relationshipMapNeighbours(id, people, links)
                            Surface(modifier = Modifier.fillMaxWidth().animateContentSize(), color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(person.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text("Confirmed connections: ${neighbours.size}", style = MaterialTheme.typography.bodySmall)
                                    TextButton(onClick = { onOpenPerson(person.contactId) }) {
                                        Text("Open profile")
                                    }
                                    if (neighbours.isEmpty()) {
                                        Text("No confirmed connections have been added for this person yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else {
                                        Text("Directly confirmed people", style = MaterialTheme.typography.labelLarge)
                                        neighbours.take(6).forEach { neighbour ->
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(neighbour.person.displayName, style = MaterialTheme.typography.bodyMedium)
                                                    Text(
                                                        neighbour.relationship.relationshipLabel +
                                                            if (neighbour.relationship.note.isBlank()) "" else " · " + neighbour.relationship.note,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 2
                                                    )
                                                }
                                                TextButton(onClick = { onOpenPerson(neighbour.person.contactId) }) {
                                                    Text("Profile")
                                                }
                                            }
                                        }
                                        if (neighbours.size > 6) {
                                            Text(
                                                "Showing 6 of ${neighbours.size} confirmed connections. The full connection list remains below.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    LegendDot(MaterialTheme.colorScheme.primary, "Map focus")
                    LegendDot(MaterialTheme.colorScheme.secondary, "People")
                    LegendDot(MaterialTheme.colorScheme.tertiary, "Confirmed person-to-person link")
                }
                Text(
                    "The rings organise the map visually. A line appears only when you have explicitly confirmed a connection between two people.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                Text("Confirmed connections · ${relationshipMapConfirmedConnectionCount(people, links)}", style = MaterialTheme.typography.labelLarge)
                if (duplicateRelationshipCounts.isNotEmpty() || invalidRelationshipCount > 0 || missingEndpointCount > 0) {
                    val warnings = buildList {
                        if (duplicateRelationshipCounts.isNotEmpty()) add("${duplicateRelationshipCounts.size} duplicate pair(s)")
                        if (invalidRelationshipCount > 0) add("${invalidRelationshipCount} invalid record(s)")
                        if (missingEndpointCount > 0) add("${missingEndpointCount} record(s) reference a missing person")
                    }
                    Text(
                        warnings.joinToString(" · ") + " need review. The map draws only valid pairs once; the list retains every record so you can repair or remove it explicitly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (links.isEmpty()) {
                    Text("No connections confirmed yet. Shared group membership is not treated as proof of a relationship.", style = MaterialTheme.typography.bodySmall)
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(links, key = { "${it.personAId}:${it.personBId}" }) { link ->
                            val a = people.firstOrNull { it.contactId == link.personAId }?.displayName ?: "Unknown person"
                            val b = people.firstOrNull { it.contactId == link.personBId }?.displayName ?: "Unknown person"
                            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("$a ↔ $b")
                                        Text(link.relationshipLabel + if (link.note.isNotBlank()) " · ${link.note}" else "", style = MaterialTheme.typography.bodySmall)
                                        val normalizedPair = normalizedRelationshipPair(link.personAId, link.personBId)
                                        when {
                                            normalizedPair == null -> Text("Invalid record · repair or remove", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                            link.personAId !in knownPersonIds || link.personBId !in knownPersonIds -> Text("Missing person · repair or remove", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                            (duplicateRelationshipCounts[normalizedPair] ?: 0) > 1 -> Text("Duplicate pair · remove one record to resolve", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                            else -> Text("Manually confirmed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        TextButton(onClick = {
                                            editingLink = link
                                            firstId = link.personAId
                                            secondId = link.personBId
                                            relation = link.relationshipLabel
                                            note = link.note
                                            showAdd = true
                                        }) { Text("Edit") }
                                        TextButton(onClick = { pendingDeleteLink = link }) { Text("Remove") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    pendingDeleteLink?.let { link ->
        AlertDialog(
            onDismissRequest = { if (!removingLink) pendingDeleteLink = null },
            title = { Text("Remove confirmed connection?") },
            text = {
                val firstName = people.firstOrNull { it.contactId == link.personAId }?.displayName ?: "Unknown person"
                val secondName = people.firstOrNull { it.contactId == link.personBId }?.displayName ?: "Unknown person"
                Text("This removes the manually confirmed connection between $firstName and $secondName. It does not delete either person's profile or imported messages.")
            },
            confirmButton = {
                TextButton(
                    enabled = !removingLink,
                    onClick = {
                        if (!removingLink) scope.launch {
                            removingLink = true
                            runCatching {
                                DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao().deleteRelationshipLink(link.personAId, link.personBId)
                                }
                                if (selectedLink?.personAId == link.personAId && selectedLink?.personBId == link.personBId) {
                                    selectedLink = null
                                }
                                refresh()
                            }.onSuccess {
                                status = "Connection removed."
                            }.onFailure {
                                status = it.message ?: "Could not remove this connection."
                            }
                            removingLink = false
                            pendingDeleteLink = null
                        }
                    }
                ) { Text(if (removingLink) "Removing…" else "Remove connection") }
            },
            dismissButton = {
                TextButton(enabled = !removingLink, onClick = { pendingDeleteLink = null }) { Text("Keep connection") }
            }
        )
    }

    if (showAdd) {
        val pairConflict = hasRelationshipPairConflict(links, editingLink, firstId, secondId)
        AlertDialog(
            onDismissRequest = { if (!savingLink) { showAdd = false; editingLink = null } },
            title = { Text(if (editingLink == null) "Confirm a connection" else "Edit confirmed connection") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (editingLink == null) "Choose two people. This is stored as user-confirmed, not AI-inferred." else "Correct the people or relationship details. Your change remains user-confirmed.")
                    Text("First person", style = MaterialTheme.typography.labelMedium)
                    people.forEach { person ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(firstId == person.contactId, onClick = { firstId = person.contactId }, enabled = !savingLink)
                            Text(person.displayName)
                        }
                    }
                    HorizontalDivider()
                    Text("Second person", style = MaterialTheme.typography.labelMedium)
                    people.filter { it.contactId != firstId }.forEach { person ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(secondId == person.contactId, onClick = { secondId = person.contactId }, enabled = !savingLink)
                            Text(person.displayName)
                        }
                    }
                    OutlinedTextField(relation, { relation = it }, label = { Text("Connection") }, singleLine = true, enabled = !savingLink)
                    OutlinedTextField(note, { note = it }, label = { Text("Optional note") }, minLines = 2, enabled = !savingLink)
                    if (pairConflict) {
                        Text(
                            "A confirmed connection already exists between these two people. Remove the duplicate entry before saving this edit.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = firstId.isNotBlank() && secondId.isNotBlank() && firstId != secondId && relation.isNotBlank() && !pairConflict && !savingLink,
                    onClick = {
                        if (!savingLink) scope.launch {
                            val ordered = normalizedRelationshipPair(firstId, secondId) ?: return@launch
                            val original = editingLink
                            val wasEditing = original != null
                            val savedAt = original?.createdAt ?: System.currentTimeMillis()
                            val updatedLink = RelationshipLink(ordered.first, ordered.second, relation.trim(), note.trim(), savedAt)
                            savingLink = true
                            try {
                                val saveResult = runCatchingCancellable {
                                    DatabaseAccess.scope.withAccess {
                                        val dao = LocalDatabase.get(context).archiveDao()
                                        if (original != null && (original.personAId != ordered.first || original.personBId != ordered.second)) {
                                            dao.deleteRelationshipLink(original.personAId, original.personBId)
                                        }
                                        dao.saveRelationshipLink(updatedLink)
                                    }
                                }
                                if (saveResult.isSuccess) {
                                    selectedLink = null
                                    showAdd = false
                                    editingLink = null
                                    firstId = ""
                                    secondId = ""
                                    relation = "Friend"
                                    note = ""
                                    status = if (wasEditing) "Confirmed connection updated." else "Connection saved as manually confirmed."
                                    runCatchingCancellable { refresh() }.onFailure { error ->
                                        status = error.message ?: "Connection saved, but the map could not refresh."
                                    }
                                } else {
                                    status = saveResult.exceptionOrNull()?.message ?: "Could not save this confirmed connection."
                                }
                            } finally {
                                savingLink = false
                            }
                        }
                    }
                ) { Text(if (savingLink) "Saving…" else if (editingLink == null) "Confirm link" else "Save changes") }
            },
            dismissButton = { TextButton(enabled = !savingLink, onClick = { showAdd = false; editingLink = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun RelationshipSuggestionReviewPanel(
    suggestions: List<RelationshipSuggestionWithPeople>,
    evidence: Map<String, List<RelationshipSuggestionEvidencePreview>>,
    expandedSuggestionId: String?,
    busySuggestionId: String?,
    onToggleEvidence: (String) -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: (String) -> Unit,
    onNotNow: (String) -> Unit
) {
    if (suggestions.isEmpty()) return
    ElevatedCard(modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Possible connections", style = MaterialTheme.typography.titleMedium)
            Text(
                "PhoenixOS noticed these possibilities in linked messages. They are suggestions, not confirmed relationships, and will not appear on the map unless you approve them.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            suggestions.forEach { item ->
                val suggestion = item.suggestion
                val id = suggestion.suggestionId
                val busy = busySuggestionId != null
                Surface(
                    modifier = Modifier.fillMaxWidth().animateContentSize(),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            item.personAName + " and " + item.personBName,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "Possible " + suggestion.relationshipLabel.lowercase() + " connection",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(suggestion.rationale, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Based on " + item.evidenceCount + " messages written by both people. Needs your confirmation.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = { onToggleEvidence(id) }, enabled = !busy) {
                            Text(if (expandedSuggestionId == id) "Hide messages" else "View messages")
                        }
                        AnimatedVisibility(
                            visible = expandedSuggestionId == id,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                (evidence[id] ?: emptyList()).forEach { preview ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Column(Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("Written by " + preview.authorName, style = MaterialTheme.typography.labelMedium)
                                            Text(
                                                preview.conversationLabel + " · " + preview.senderLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                preview.body,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 4
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(onClick = { onConfirm(id) }, enabled = !busy, modifier = Modifier.weight(1f)) {
                                Text(if (busySuggestionId == id) "Saving…" else "Confirm")
                            }
                            OutlinedButton(onClick = { onDismiss(id) }, enabled = !busy, modifier = Modifier.weight(1f)) {
                                Text("Not correct")
                            }
                        }
                        TextButton(onClick = { onNotNow(id) }, enabled = !busy) {
                            Text("Not now")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RelationshipNetwork(
    people: List<ContactIdentity>,
    links: List<RelationshipLink>,
    selectedId: String?,
    selectedLink: RelationshipLink?,
    onSelect: (String) -> Unit,
    onSelectLink: (RelationshipLink) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val surface = MaterialTheme.colorScheme.surfaceVariant
    val textColor = MaterialTheme.colorScheme.onSurface
    val youTextColor = MaterialTheme.colorScheme.onPrimary
    val density = androidx.compose.ui.platform.LocalDensity.current
    val nodeRadius = with(density) { 14.dp.toPx() }
    val selectedNodeScale by animateFloatAsState(
        targetValue = if (selectedId == null) 1f else 1.16f,
        label = "Relationship node selection"
    )
    var zoom by remember(people) { mutableFloatStateOf(1f) }
    var pan by remember(people) { mutableStateOf(Offset.Zero) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Pinch or drag to explore", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton(onClick = { zoom = (zoom / 1.2f).coerceAtLeast(0.65f) }, modifier = Modifier.semantics { contentDescription = "Zoom out" }) { Text("−") }
            Text("${(zoom * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
            TextButton(onClick = { zoom = (zoom * 1.2f).coerceAtMost(3f) }, modifier = Modifier.semantics { contentDescription = "Zoom in" }) { Text("+") }
            TextButton(onClick = { zoom = 1f; pan = Offset.Zero }) { Text("Reset") }
        }
        Canvas(
            Modifier.fillMaxWidth().height(420.dp)
                .semantics { contentDescription = relationshipMapAccessibilityDescription(people, links, selectedId) }
                .pointerInput(people) {
                    detectTransformGestures { _, panChange, zoomChange, _ ->
                        zoom = (zoom * zoomChange).coerceIn(0.65f, 3f)
                        pan = Offset(
                            (pan.x + panChange.x).coerceIn(-size.width.toFloat(), size.width.toFloat()),
                            (pan.y + panChange.y).coerceIn(-size.height.toFloat(), size.height.toFloat())
                        )
                    }
                }
                .pointerInput(people, zoom, pan) {
                    detectTapGestures { tap ->
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val nodes = mapNodes(people, size.width.toFloat(), size.height.toFloat(), nodeRadius, selectedId).map { node ->
                            node.copy(point = transformRelationshipMapPoint(node.point, center, zoom, pan))
                        }
                        val nearestNode = nodes.minByOrNull { (it.point - tap).getDistance() }
                        if (nearestNode != null && (nearestNode.point - tap).getDistance() <= nodeRadius * 1.8f) {
                            onSelect(nearestNode.person.contactId)
                        } else {
                            val hit = links.mapNotNull { link ->
                                val a = nodes.firstOrNull { it.person.contactId == link.personAId } ?: return@mapNotNull null
                                val b = nodes.firstOrNull { it.person.contactId == link.personBId } ?: return@mapNotNull null
                                link to distanceToSegment(tap, a.point, b.point)
                            }.minByOrNull { it.second }
                            hit?.takeIf { it.second <= 18.dp.toPx() }?.first?.let(onSelectLink)
                        }
                    }
                }
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val nodes = mapNodes(people, size.width, size.height, nodeRadius, selectedId).map { node ->
                node.copy(point = transformRelationshipMapPoint(node.point, center, zoom, pan))
            }
            val orbitUnit = min(size.width, size.height)
            drawPath(
                relationshipHexagonPath(center, orbitUnit * 0.27f),
                primary.copy(alpha = 0.14f),
                style = Stroke(width = 1.dp.toPx())
            )
            drawPath(
                relationshipHexagonPath(center, orbitUnit * 0.40f),
                secondary.copy(alpha = 0.12f),
                style = Stroke(width = 1.dp.toPx())
            )
            links.forEach { link ->
                val a = nodes.firstOrNull { it.person.contactId == link.personAId }
                val b = nodes.firstOrNull { it.person.contactId == link.personBId }
                if (a != null && b != null) {
                    val chosen = selectedLink?.let { it.personAId == link.personAId && it.personBId == link.personBId } == true
                    val emphasis = relationshipMapLinkEmphasis(link, selectedId)
                    drawLine(
                        tertiary.copy(alpha = emphasis),
                        a.point,
                        b.point,
                        strokeWidth = if (chosen) 6.dp.toPx() else if (emphasis >= 1f) 3.dp.toPx() else 1.5.dp.toPx()
                    )
                }
            }
            nodes.forEach { node ->
                val chosen = node.person.contactId == selectedId
                val emphasis = relationshipMapNodeEmphasis(node.person.contactId, selectedId, links)
                val outerRadius = nodeRadius * (if (chosen) selectedNodeScale else 1f) + if (chosen) 4.dp.toPx() else 0f
                drawPath(
                    relationshipHexagonPath(node.point, outerRadius),
                    (if (chosen) primary else secondary).copy(alpha = emphasis)
                )
                drawPath(relationshipHexagonPath(node.point, outerRadius - 3.dp.toPx()), surface)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = textColor.toArgb()
                    alpha = (255 * emphasis).toInt()
                    textAlign = Paint.Align.CENTER
                    textSize = 10.dp.toPx()
                    isFakeBoldText = chosen
                }
                drawContext.canvas.nativeCanvas.drawText(node.person.displayName.take(11), node.point.x, node.point.y + nodeRadius + 14.dp.toPx(), paint)
            }
            if (!relationshipMapHasFocalPerson(people, selectedId)) {
                drawPath(relationshipHexagonPath(center, nodeRadius * 1.22f), primary)
                val youPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = youTextColor.toArgb(); textAlign = Paint.Align.CENTER; textSize = 11.dp.toPx(); isFakeBoldText = true
                }
                drawContext.canvas.nativeCanvas.drawText("YOU", center.x, center.y + 4.dp.toPx(), youPaint)
            }
        }
    }
}

private fun distanceToSegment(point: Offset, start: Offset, end: Offset): Float {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val lengthSquared = dx * dx + dy * dy
    if (lengthSquared == 0f) return (point - start).getDistance()
    val projection = (((point.x - start.x) * dx + (point.y - start.y) * dy) / lengthSquared).coerceIn(0f, 1f)
    val closest = Offset(start.x + projection * dx, start.y + projection * dy)
    return (point - closest).getDistance()
}
@Composable
private fun LegendDot(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Surface(Modifier.size(9.dp), shape = MaterialTheme.shapes.small, color = color) {}
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}
