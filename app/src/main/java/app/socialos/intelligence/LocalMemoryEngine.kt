package app.socialos.intelligence

import app.socialos.data.ArchiveDao
import app.socialos.data.PersonInsight
import app.socialos.data.SocialMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Builds persistent, evidence-linked people memory from imported messages.
 *
 * This is deliberately extractive and conservative: it records repeated topics,
 * not personality, emotion, intent, demographics, or inferred relationships.
 * Every observation points back to archived messages and user-confirmed records
 * are never overwritten by this machine-generated path.
 */
data class LocalMemoryBuildResult(
    val analysedMessages: Int,
    val candidateMemories: Int,
    val savedMemories: Int,
    val protectedMemories: Int
)

object LocalMemoryEngine {
    /**
     * Input must contain only messages authored by the linked person, not the user's
     * outgoing messages or other participants' messages.
     */
    fun analysePerson(
        contactId: String,
        authoredMessages: List<SocialMessage>,
        now: Long
    ): List<LocalPersonInsightAnalyzer.Draft> {
        require(contactId.isNotBlank())
        val verifiedAuthorship = authoredMessages.filter { !it.isOutgoing && it.id > 0L }
        return LocalPersonInsightAnalyzer.analyse(contactId, verifiedAuthorship, now)
    }

    /**
     * Persists new observations through a DAO transaction. Existing user-confirmed
     * corrections, dismissed memories, and changed machine claims are left untouched.
     */
    suspend fun buildPersonMemory(
        archiveDao: ArchiveDao,
        contactId: String,
        authoredMessages: List<SocialMessage>,
        now: Long = System.currentTimeMillis()
    ): LocalMemoryBuildResult {
        val drafts = withContext(Dispatchers.Default) {
            analysePerson(contactId, authoredMessages, now)
        }
        return persistPersonMemory(
            archiveDao = archiveDao,
            drafts = drafts,
            analysedMessages = authoredMessages.count { !it.isOutgoing && it.id > 0L }
        )
    }

    suspend fun persistPersonMemory(
        archiveDao: ArchiveDao,
        drafts: List<LocalPersonInsightAnalyzer.Draft>,
        analysedMessages: Int
    ): LocalMemoryBuildResult {
        var saved = 0
        for (draft in drafts) {
            if (archiveDao.rememberObservedPersonInsight(draft.insight, draft.evidence)) saved++
        }
        return LocalMemoryBuildResult(
            analysedMessages = analysedMessages,
            candidateMemories = drafts.size,
            savedMemories = saved,
            protectedMemories = (drafts.size - saved).coerceAtLeast(0)
        )
    }

    /** A compact, clearly attributed prompt line; never implies a verified personality trait. */
    fun promptLine(personName: String, insight: PersonInsight): String {
        val safeName = personName.filterNot { it.isISOControl() }.trim().take(64)
        val safeStatement = insight.statement.filterNot { it.isISOControl() }.trim().take(240)
        val source = if (insight.origin == "user_confirmed") "User-confirmed" else "Observed repeatedly in archived messages"
        return if (safeName.isBlank() || safeStatement.isBlank()) "" else "$safeName — $source: $safeStatement"
    }

    fun promptContextLine(
        personName: String,
        context: app.socialos.data.PersonInsightPromptContext
    ): app.socialos.data.PersonInsightPromptContext {
        val source = if (context.origin == "user_confirmed") "User-confirmed" else "Observed repeatedly in archived messages"
        val line = promptLine(personName, context.statement, source)
        return context.copy(category = "People memory", statement = line)
    }

    private fun promptLine(personName: String, statement: String, source: String): String {
        val safeName = personName.filterNot { it.isISOControl() }.trim().take(64)
        val safeStatement = statement.filterNot { it.isISOControl() }.trim().take(240)
        return if (safeName.isBlank() || safeStatement.isBlank()) "" else "$safeName — $source: $safeStatement"
    }
}
