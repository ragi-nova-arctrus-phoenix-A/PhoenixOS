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
        DatabaseAccess.scope.withAccess {
        val db = LocalDatabase.get(context)
        val archive = db.archiveDao()
        val linkedContactIds = archive.linkedContactIdsForConversation(conversationKey)
        linkedContactIds.map { contactId ->
            val modelReady = runtime.state.value.ready
            LocalMemoryEngine.buildPersonMemoryFromArchive(
                archiveDao = archive,
                contactId = contactId,
                pageSize = 250,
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
                            // The archive's deterministic analysis and validated evidence
                            // remain useful even if native conversation cleanup fails.
                        }
                    }
                }
            )
        }
    }
}
