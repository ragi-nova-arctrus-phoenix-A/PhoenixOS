package app.socialos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import app.socialos.intelligence.CommunicationStyleProfile
import app.socialos.intelligence.LocalContextBundle
import app.socialos.intelligence.LocalModelPromptBuilder
import app.socialos.intelligence.LocalModelRuntimeAdapter
import app.socialos.intelligence.LocalReplyParser
import app.socialos.intelligence.ReplyDraft
import app.socialos.intelligence.ReplyDraftCopyFormatter
import app.socialos.intelligence.ReplyLanguagePreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Restores the existing three-style reply drafting path without adding any send capability. */
@Composable
internal fun ReplySuggestionsCard(
    context: LocalContextBundle,
    runtime: LocalModelRuntimeAdapter,
    styleProfile: CommunicationStyleProfile?,
    replyLanguage: ReplyLanguagePreference,
    busy: Boolean,
    modifier: Modifier = Modifier
) {
    val runtimeState by runtime.state.collectAsState()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var drafts by remember { mutableStateOf<List<ReplyDraft>>(emptyList()) }
    var status by remember { mutableStateOf("") }
    var generating by remember { mutableStateOf(false) }
    var generationJob by remember { mutableStateOf<Job?>(null) }
    var requestRevision by remember { mutableStateOf(0) }
    LaunchedEffect(context.messages, context.mediaContext, context.personInsights, styleProfile, replyLanguage) {
        generationJob?.cancel()
        requestRevision += 1
        drafts = emptyList()
        status = ""
    }
    val latestIncoming = remember(context.messages) {
        LocalModelPromptBuilder.latestIncomingMessage(context.messages)
    }
    val canGenerate = latestIncoming != null && runtimeState.ready && !busy && !generating && !runtimeState.generating

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text("Reply suggestions", style = MaterialTheme.typography.titleSmall)
            Text(
                "Get three editable ideas based on the latest received message. PhoenixOS never sends them.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (latestIncoming == null) return@Button
                        drafts = emptyList()
                        status = ""
                        val requestedRevision = requestRevision
                        generationJob = scope.launch {
                            generating = true
                            status = "Drafting locally…"
                            try {
                                runtime.resetConversation()
                                runtime.generate(
                                    LocalModelPromptBuilder.buildReplyPrompt(
                                        messages = context.messages,
                                        focus = "Reply naturally to the latest received message.",
                                        mediaContext = context.mediaContext,
                                        personInsights = context.personInsights,
                                        styleProfile = styleProfile,
                                        replyLanguage = replyLanguage
                                    )
                                )
                                val result = LocalReplyParser.parse(runtime.state.value.response)
                                if (requestRevision == requestedRevision) {
                                    if (result.size == 3) {
                                        drafts = result
                                        status = "Generated on this device · review and edit before copying."
                                    } else {
                                        status = "The local model did not return three valid distinct drafts. Try again."
                                    }
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                if (requestRevision == requestedRevision) {
                                    status = "Reply drafting failed. Please try again."
                                }
                            } finally {
                                runCatching { runtime.resetConversation() }
                                generating = false
                                generationJob = null
                            }
                        }
                    },
                    enabled = canGenerate
                ) {
                    Text(if (generating) "Drafting…" else "Suggest replies")
                }
                if (drafts.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(ReplyDraftCopyFormatter.format(drafts)))
                            status = "Copied all three drafts."
                        }
                    ) { Text("Copy all") }
                }
            }
            if (latestIncoming == null) {
                Text(
                    "Prepare a conversation containing a received message to enable reply suggestions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (!runtimeState.ready) {
                Text(
                    "Load a compatible local model in Settings → Local AI model to enable reply suggestions. This feature is disabled until a model is loaded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (status.isNotBlank()) {
                Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            drafts.forEachIndexed { index, draft ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(draft.style.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(
                        value = draft.text,
                        onValueChange = { edited ->
                            drafts = drafts.toMutableList().also { updated ->
                                updated[index] = draft.copy(text = edited)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        maxLines = 5,
                        label = { Text("${draft.style.label} reply") }
                    )
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(draft.text))
                        status = "${draft.style.label} draft copied."
                    }) { Text("Copy this draft") }
                }
            }
        }
    }
}
