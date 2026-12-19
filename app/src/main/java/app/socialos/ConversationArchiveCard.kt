package app.socialos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.socialos.data.ArchivedConversation
import app.socialos.data.SocialMessage
import app.socialos.data.SourceImport
import app.socialos.data.SourceImportDeletionPreview
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun ConversationArchiveCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var conversations by remember { mutableStateOf<List<ArchivedConversation>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var messageSearch by remember { mutableStateOf("") }
    var platformFilter by remember { mutableStateOf("All") }
    var dateFilter by remember { mutableStateOf("All time") }
    var newestFirst by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf<ArchivedConversation?>(null) }
    var messages by remember { mutableStateOf<List<SocialMessage>>(emptyList()) }
    var sourceImports by remember { mutableStateOf<List<SourceImport>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var deletingConversation by remember { mutableStateOf<ArchivedConversation?>(null) }
    var resettingAssistantSession by remember { mutableStateOf<ArchivedConversation?>(null) }
    var resettingAssistantSessionBusy by remember { mutableStateOf(false) }
    var deletionInProgress by remember { mutableStateOf(false) }
    var deletingSource by remember { mutableStateOf<SourceImport?>(null) }
    var sourceDeletionInProgress by remember { mutableStateOf(false) }
    var sourceDeletionPreview by remember { mutableStateOf<SourceImportDeletionPreview?>(null) }
    var sourcePreviewLoading by remember { mutableStateOf(false) }
    var sourceRefreshToken by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        loading = true
        conversations = runCatching {
            DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context).archiveDao().conversations()
            }
        }.getOrDefault(emptyList())
        loading = false
    }
    LaunchedEffect(deletingSource?.importId) {
        val importId = deletingSource?.importId
        sourceDeletionPreview = null
        if (importId != null) {
            sourcePreviewLoading = true
            try {
                sourceDeletionPreview = DatabaseAccess.scope.withAccess {
                    LocalDatabase.get(context).archiveDao().sourceImportDeletionPreview(importId)
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                sourceDeletionPreview = null
            } finally {
                sourcePreviewLoading = false
            }
        } else {
            sourcePreviewLoading = false
        }
    }

    LaunchedEffect(selected?.conversationKey, sourceRefreshToken) {
        val key = selected?.conversationKey
        sourceImports = if (key == null) emptyList() else runCatching {
            DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context).archiveDao().importsForConversation(key)
            }
        }.getOrDefault(emptyList())
    }

    LaunchedEffect(selected?.conversationKey, messageSearch, sourceRefreshToken) {
        val key = selected?.conversationKey
        messages = if (key == null) emptyList() else runCatching {
            DatabaseAccess.scope.withAccess {
                val messageDao = LocalDatabase.get(context).messageDao()
                if (messageSearch.isBlank()) {
                    messageDao.recentMessagesForConversation(key).asReversed()
                } else {
                    messageDao.searchMessagesInConversation(key, messageSearch.trim()).asReversed()
                }
            }
        }.getOrDefault(emptyList())
    }

    val cutoff = when (dateFilter) {
        "7 days" -> System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
        "30 days" -> System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L
        else -> Long.MIN_VALUE
    }
    val visible = conversations.filter { conversation ->
        val matchesPlatform = platformFilter == "All" ||
            conversation.platform.equals(platformFilter, ignoreCase = true)
        val matchesSearch = search.isBlank() ||
            conversation.displayLabel.contains(search, ignoreCase = true) ||
            conversation.platform.contains(search, ignoreCase = true)
        val matchesDate = conversation.lastImportedAt >= cutoff
        matchesPlatform && matchesSearch && matchesDate
    }.let { filtered ->
        if (newestFirst) filtered.sortedByDescending { it.lastImportedAt }
        else filtered.sortedBy { it.lastImportedAt }
    }

    AuroraGlassSurface(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Conversation archive", style = MaterialTheme.typography.titleMedium)
            Text(
                "Browse imported chats stored on this device.",
                style = MaterialTheme.typography.bodySmall
            )
            if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search conversations") },
                singleLine = true
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("All", "WhatsApp", "Instagram", "Facebook Messenger", "Android SMS export"), key = { it }) { platform ->
                    FilterChip(
                        selected = platformFilter == platform,
                        onClick = { platformFilter = platform },
                        label = { Text(platform) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All time", "7 days", "30 days").forEach { range ->
                    FilterChip(
                        selected = dateFilter == range,
                        onClick = { dateFilter = range },
                        label = { Text(range) }
                    )
                }
            }
            TextButton(onClick = { newestFirst = !newestFirst }) {
                Text(if (newestFirst) "Newest first · change order" else "Oldest first · change order")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Text(
                    if (visible.size == conversations.size) "${visible.size} conversations"
                    else "${visible.size} of ${conversations.size} conversations",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val hasActiveFilters = search.isNotBlank() || platformFilter != "All" || dateFilter != "All time" || !newestFirst
                if (hasActiveFilters) {
                    TextButton(
                        onClick = {
                            search = ""
                            platformFilter = "All"
                            dateFilter = "All time"
                            newestFirst = true
                        }
                    ) { Text("Reset view") }
                }
            }
            AnimatedVisibility(
                visible = loading,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Text("Loading your local archive…", style = MaterialTheme.typography.bodySmall)
                }
            }
            AnimatedVisibility(
                visible = !loading && visible.isEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (conversations.isEmpty()) "Your archive is empty. Import a conversation to get started."
                        else "No conversations match the current search and filters.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (!loading && visible.isNotEmpty()) {
                visible.forEach { conversation ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().animateContentSize(),
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected?.conversationKey == conversation.conversationKey) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                        }
                    ) {
                        TextButton(
                            onClick = {
                                val opening = selected?.conversationKey != conversation.conversationKey
                                selected = if (opening) conversation else null
                                if (opening) messageSearch = ""
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(conversation.displayLabel, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    "${conversation.platform} · Updated ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(conversation.lastImportedAt))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = selected != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                selected?.let { conversation ->
                androidx.compose.material3.HorizontalDivider()
                Text(conversation.displayLabel, style = MaterialTheme.typography.titleSmall)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Import sources", style = MaterialTheme.typography.labelLarge)
                        Text(
                            if (sourceImports.isEmpty()) "No source-file provenance is available for this conversation."
                            else "${sourceImports.size} source file(s) recorded. These are local import records, not live account connections.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        sourceImports.forEach { source ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(source.sourceLabel, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${source.platform} · ${source.messageCount} exported message(s) · Imported ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(source.importedAt))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(
                                    onClick = { deletingSource = source },
                                    enabled = !sourceDeletionInProgress && !deletionInProgress
                                ) { Text("Remove this import") }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { resettingAssistantSession = conversation },
                    enabled = !deletionInProgress && !sourceDeletionInProgress && !resettingAssistantSessionBusy
                ) { Text("Reset AI chat for this conversation") }
                TextButton(
                    onClick = { deletingConversation = conversation },
                    enabled = !deletionInProgress && !sourceDeletionInProgress
                ) { Text("Delete this conversation") }
                OutlinedTextField(
                    value = messageSearch,
                    onValueChange = { messageSearch = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Search messages in this conversation") },
                    singleLine = true
                )
                Text(
                    if (messageSearch.isBlank()) "Showing the latest ${messages.size} messages."
                    else "${messages.size} matching messages (up to 100).",
                    style = MaterialTheme.typography.bodySmall
                )
                if (messages.isEmpty()) {
                    Text("No messages found for this conversation.")
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        messages.forEach { message ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = if (message.isOutgoing) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f)
                                }
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        if (message.isOutgoing) "You" else message.sender,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(message.body, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                            .format(Date(message.receivedAt)),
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
        }
    }

    deletingSource?.let { source ->
        AlertDialog(
            onDismissRequest = { if (!sourceDeletionInProgress) deletingSource = null },
            title = { Text("Remove imported source?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "This removes PhoenixOS’s local import record for ${source.sourceLabel}; the original file in your storage is not deleted. Messages also supplied by another imported file will be kept. Messages with no remaining source will be permanently deleted, along with their media references and message-derived evidence. The conversation and confirmed sender links are kept when other source files remain. This cannot be undone."
                    )
                    when {
                        sourcePreviewLoading -> Text("Calculating which messages are unique to this import…")
                        sourceDeletionPreview == null -> Text(
                            "The impact preview is unavailable. Close this dialog and try again before removing the import.",
                            color = MaterialTheme.colorScheme.error
                        )
                        else -> Text(
                            "${sourceDeletionPreview!!.uniqueMessageCount} message(s) will be removed; ${sourceDeletionPreview!!.sharedMessageCount} shared message(s) will be retained. Counts are rechecked atomically when you confirm."
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !sourceDeletionInProgress && !deletionInProgress && !sourcePreviewLoading && sourceDeletionPreview != null,
                    onClick = {
                        if (sourceDeletionInProgress) return@TextButton
                        scope.launch {
                            sourceDeletionInProgress = true
                            try {
                                val result = DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao().deleteSourceImportData(source.importId)
                                }
                                if (result == null) {
                                    status = "This source file was already removed."
                                } else if (result.conversationDeleted) {
                                    conversations = conversations.filterNot { it.conversationKey == source.conversationKey }
                                    if (selected?.conversationKey == source.conversationKey) {
                                        selected = null
                                        messages = emptyList()
                                        sourceImports = emptyList()
                                        messageSearch = ""
                                    }
                                    status = "Source deleted. Removed ${result.deletedMessageCount} message(s); the conversation is now empty."
                                } else {
                                    conversations = DatabaseAccess.scope.withAccess {
                                        LocalDatabase.get(context).archiveDao().conversations()
                                    }
                                    sourceRefreshToken++
                                    status = "Source deleted. Removed ${result.deletedMessageCount} message(s); ${result.remainingSourceCount} source file(s) remain."
                                }
                                deletingSource = null
                            } catch (error: Exception) {
                                if (error is CancellationException) throw error
                                status = error.message ?: "Could not delete this source file."
                            } finally {
                                sourceDeletionInProgress = false
                            }
                        }
                    }
                ) { Text(if (sourceDeletionInProgress) "Removing…" else "Remove import permanently") }
            },
            dismissButton = {
                TextButton(
                    enabled = !sourceDeletionInProgress,
                    onClick = { deletingSource = null; sourceDeletionPreview = null }
                ) { Text("Cancel") }
            }
        )
    }

    resettingAssistantSession?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!resettingAssistantSessionBusy) resettingAssistantSession = null },
            title = { Text("Reset this conversation's AI chat?") },
            text = {
                Text("This clears only PhoenixOS's saved assistant transcript for ${target.displayLabel}. Imported messages, source files, People profiles and confirmed relationships are kept. The assistant can prepare a fresh conversation from the same imported history.")
            },
            confirmButton = {
                TextButton(
                    enabled = !resettingAssistantSessionBusy,
                    onClick = {
                        if (resettingAssistantSessionBusy) return@TextButton
                        scope.launch {
                            resettingAssistantSessionBusy = true
                            try {
                                val sessionId = "conversation:${target.conversationKey}"
                                DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao().clearLocalAiChatTurns(sessionId)
                                }
                                status = "AI chat reset. Imported conversation history was kept."
                                resettingAssistantSession = null
                            } catch (error: Exception) {
                                if (error is CancellationException) throw error
                                status = error.message ?: "Could not reset this conversation's AI chat."
                            } finally {
                                resettingAssistantSessionBusy = false
                            }
                        }
                    }
                ) { Text(if (resettingAssistantSessionBusy) "Resetting…" else "Reset AI chat") }
            },
            dismissButton = {
                TextButton(
                    enabled = !resettingAssistantSessionBusy,
                    onClick = { resettingAssistantSession = null }
                ) { Text("Cancel") }
            }
        )
    }

    deletingConversation?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!deletionInProgress) deletingConversation = null },
            title = { Text("Delete imported conversation?") },
            text = {
                Text(
                    "This permanently removes ${target.displayLabel} and its messages from this device, including source-import records, sender links, media references, and derived evidence. Saved person profiles and manually confirmed relationships remain. Older insight versions may show their source messages as unavailable. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !deletionInProgress,
                    onClick = {
                        if (deletionInProgress) return@TextButton
                        scope.launch {
                            deletionInProgress = true
                            try {
                                val deletedCount = DatabaseAccess.scope.withAccess {
                                    LocalDatabase.get(context).archiveDao().deleteConversationData(target.conversationKey)
                                }
                                if (deletedCount == null) {
                                    status = "This conversation was already removed."
                                } else {
                                    conversations = conversations.filterNot { it.conversationKey == target.conversationKey }
                                    if (selected?.conversationKey == target.conversationKey) {
                                        selected = null
                                        messages = emptyList()
                                        messageSearch = ""
                                    }
                                    status = "Conversation deleted. Removed $deletedCount message(s) from this device."
                                }
                                deletingConversation = null
                            } catch (error: Exception) {
                                if (error is CancellationException) throw error
                                status = error.message ?: "Could not delete this conversation."
                            } finally {
                                deletionInProgress = false
                            }
                        }
                    }
                ) { Text(if (deletionInProgress) "Deleting…" else "Delete permanently") }
            },
            dismissButton = {
                TextButton(
                    enabled = !deletionInProgress,
                    onClick = { deletingConversation = null }
                ) { Text("Cancel") }
            }
        )
    }
}
