package app.socialos.intelligence

import app.socialos.data.ArchiveDao
import app.socialos.data.PersonInsight
import app.socialos.data.MessageDao
import app.socialos.data.SocialMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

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

    /**
     * Analyses every linked incoming message using bounded keyset pages. No fixed
     * 1,000-message cutoff: large archives are processed without loading the full
     * person's history into memory at once.
     */
    suspend fun buildPersonMemoryFromArchive(
        archiveDao: ArchiveDao,
        contactId: String,
        pageSize: Int = 250,
        now: Long = System.currentTimeMillis()
    ): LocalMemoryBuildResult {
        require(contactId.isNotBlank() && pageSize in 50..500)
        val accumulator = LocalPersonInsightAnalyzer.newAccumulator(contactId, now)
        var beforeTime: Long? = null
        var beforeId: Long? = null
        var analysed = 0
        while (true) {
            val page = archiveDao.incomingMessagesForContactAnalysisPage(
                contactId, pageSize, beforeTime, beforeId
            )
            if (page.isEmpty()) break
            accumulator.addPage(page)
            analysed += page.size
            val oldest = page.last()
            beforeTime = oldest.receivedAt
            beforeId = oldest.id
            if (page.size < pageSize) break
        }
        val drafts = withContext(Dispatchers.Default) { accumulator.finish() }
        var saved = 0
        for (draft in drafts) {
            val historyId = UUID.randomUUID().toString()
            if (archiveDao.rememberObservedPersonInsightAutomatically(
                    draft.insight, draft.evidence, historyId
                )
            ) saved++
        }
        return LocalMemoryBuildResult(
            analysedMessages = analysed,
            candidateMemories = drafts.size,
            savedMemories = saved,
            protectedMemories = (drafts.size - saved).coerceAtLeast(0)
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

    /**
     * Query-time retrieval over the persistent full-history lexical and event indexes.
     * It returns only source messages; indexed terms/signals are never treated as facts.
     */
    suspend fun retrieveRelevantMessages(
        archiveDao: ArchiveDao,
        messageDao: MessageDao,
        conversationKeys: List<String>,
        query: String,
        maxMessages: Int = 24
    ): List<SocialMessage> {
        require(maxMessages > 0)
        val terms = ConversationMemoryIndexer.expandQueryTerms(query).take(24)
        val signalTypes = ConversationMemoryIndexer.signalTypesForQuery(query)
        if (terms.isEmpty() && signalTypes.isEmpty()) return emptyList()
        val ids = LinkedHashSet<Long>()
        val keys = conversationKeys.filter(String::isNotBlank).distinct().take(12)
        val perConversationLimit = (maxMessages / (keys.size.coerceAtLeast(1) * 2)).coerceAtLeast(1)
        keys.forEach { key ->
            if (terms.isNotEmpty()) {
                archiveDao.conversationMemoryEvidenceForTerms(key, terms, perConversationLimit)
                    .forEach { ids += it.messageId }
            }
            if (signalTypes.isNotEmpty()) {
                archiveDao.conversationMemorySignalsForTypes(key, signalTypes, perConversationLimit)
                    .forEach { ids += it.messageId }
            }
        }
        if (ids.isEmpty()) return emptyList()
        return messageDao.messagesByIds(ids.take(maxMessages).toList())
            .sortedWith(compareBy<SocialMessage> { it.receivedAt }.thenBy { it.id })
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
