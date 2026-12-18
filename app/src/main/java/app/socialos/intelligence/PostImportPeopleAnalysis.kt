package app.socialos.intelligence

import android.content.Context
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val postImportAnalysisMutex = Mutex()

/**
 * Starts evidence-backed People memory construction immediately after an import
 * has an explicit sender-to-person link. It never guesses identities and remains
 * safe to call for conversations that currently have no linked people.
 */
internal suspend fun analyseLinkedPeopleAfterImport(
    context: Context,
    conversationKey: String,
    runtime: LocalModelRuntimeAdapter
): List<LocalMemoryBuildResult> {
    if (conversationKey.isBlank()) return emptyList()
    return postImportAnalysisMutex.withLock {
        // Keep the database lease short: never hold maintenance admission while
        // the local model is generating over a batch of imported messages.
        val linkedContactIds = DatabaseAccess.scope.withAccess {
            LocalDatabase.get(context).archiveDao()
                .linkedContactIdsForConversation(conversationKey)
        }
        linkedContactIds.map { contactId ->
            val modelReady = runtime.state.value.ready
            LocalMemoryEngine.buildPersonMemoryFromArchive(
                contactId = contactId,
                pageSize = 250,
                now = System.currentTimeMillis(),
                generateModelResponse = if (!modelReady) null else { prompt ->
                    runtime.resetConversation()
                    try {
                        runtime.generate(prompt)
                        runtime.state.value.response
                    } finally {
                        // Each batch is isolated; imported text from one batch must not
                        // become conversational instructions or context for the next.
                        try {
                            runtime.resetConversation()
                        } catch (_: Exception) {
                            // Keep already validated observations if native cleanup fails.
                        }
                    }
                },
                loadPage = { beforeTime, beforeId ->
                    DatabaseAccess.scope.withAccess {
                        LocalDatabase.get(context).archiveDao()
                            .incomingMessagesForContactAnalysisPage(
                                contactId, 250, beforeTime, beforeId
                            )
                    }
                },
                persistDraft = { draft, historyId ->
                    DatabaseAccess.scope.withAccess {
                        LocalDatabase.get(context).archiveDao()
                            .rememberObservedPersonInsightAutomatically(
                                draft.insight, draft.evidence, historyId
                            )
                    }
                },
                loadExistingInsights = {
                    DatabaseAccess.scope.withAccess {
                        LocalDatabase.get(context).archiveDao().activePersonInsights(contactId)
                    }
                },
                persistLongitudinalDraft = { draft, _ ->
                    DatabaseAccess.scope.withAccess {
                        LocalDatabase.get(context).archiveDao()
                            .rememberObservedPersonInsight(draft.insight, draft.evidence)
                    }
                }
            )
        }
    }
}
