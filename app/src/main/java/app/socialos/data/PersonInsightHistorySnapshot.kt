package app.socialos.data

/** Builds an immutable local snapshot before a user correction replaces an insight. */
internal object PersonInsightHistorySnapshot {
    fun create(
        historyId: String,
        insight: PersonInsight,
        evidenceMessageIds: Collection<Long>,
        archivedAt: Long
    ): PersonInsightHistory? {
        if (historyId.isBlank() || evidenceMessageIds.any { it <= 0L }) return null
        val ids = evidenceMessageIds.distinct().sorted()
        return PersonInsightHistory(
            historyId = historyId,
            insightId = insight.insightId,
            statement = insight.statement,
            confidence = insight.confidence,
            origin = insight.origin,
            status = insight.status,
            createdAt = insight.createdAt,
            updatedAt = insight.updatedAt,
            lastObservedAt = insight.lastObservedAt,
            evidenceMessageIds = ids.joinToString(","),
            archivedAt = archivedAt
        )
    }
}
