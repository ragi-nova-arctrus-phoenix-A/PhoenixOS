package app.socialos.data

/** Fail-closed rules for user review of locally generated person insights. */
internal const val MAX_PERSON_INSIGHT_HISTORY_PER_INSIGHT = 50

internal object PersonInsightReviewPolicy {
    fun filterHistoryVersions(history: List<PersonInsightHistory>, query: String): List<PersonInsightHistory> {
        val normalized = query.trim()
        if (normalized.isEmpty()) return history
        // Include Unicode separator characters (for example NBSP and em-space), not only ASCII whitespace.
        val terms = normalized.split(Regex("[\\s\\p{Z}]+")).filter { it.isNotBlank() }
        return history.filter { version ->
            val searchableText = listOf(
                version.statement,
                version.origin,
                version.origin.replace('_', ' '),
                version.status,
                evidenceFrequencyLabel(version.origin, version.confidence)
            ).joinToString(" ")
            terms.all { term ->
                searchableText.contains(term, ignoreCase = true) ||
                    version.evidenceMessageIds.split(",").any { it.trim() == term }
            }
        }
    }

    fun canDismiss(targetStatus: String, statement: String): Boolean =
        targetStatus == "dismissed" && statement.isNotBlank()

    fun canConfirm(statement: String): Boolean = statement.isNotBlank()

    fun isMeaningfulCorrection(currentStatement: String, proposedStatement: String): Boolean =
        proposedStatement.isNotBlank() && currentStatement.trim() != proposedStatement.trim()

    fun evidenceFrequencyLabel(origin: String, confidence: Float): String = when {
        origin == "user_confirmed" -> "User-confirmed wording"
        !confidence.isFinite() -> "Evidence frequency unavailable"
        else -> "Observed in ${(confidence.coerceIn(0f, 1f) * 100).toInt()}% of linked messages"
    }

    fun shouldDismissPendingProposal(reviewSucceeded: Boolean, targetStatus: String): Boolean =
        reviewSucceeded && targetStatus in setOf("dismissed", "corrected")

    fun parseHistoryEvidenceIds(serialized: String): List<Long>? {
        if (serialized.isBlank()) return null
        val ids = serialized.split(",").map { it.toLongOrNull() ?: return null }
        if (ids.isEmpty() || ids.any { it <= 0L } || ids.distinct().size != ids.size) return null
        return ids.sorted()
    }

    fun canRestoreHistory(
        currentInsightId: String,
        currentStatus: String,
        historyInsightId: String,
        historyStatus: String,
        historyStatement: String,
        historyConfidence: Float,
        historyEvidenceIds: Collection<Long>,
        liveEvidenceIds: Collection<Long>
    ): Boolean =
        currentInsightId.isNotBlank() &&
            currentInsightId == historyInsightId &&
            currentStatus == "active" &&
            historyStatus == "active" &&
            historyStatement.isNotBlank() &&
            historyConfidence.isFinite() &&
            historyConfidence in 0f..1f &&
            historyEvidenceIds.isNotEmpty() &&
            historyEvidenceIds.all { it > 0L } &&
            historyEvidenceIds.distinct().size == historyEvidenceIds.size &&
            liveEvidenceIds.distinct().size == liveEvidenceIds.size &&
            historyEvidenceIds.sorted() == liveEvidenceIds.sorted()

    fun isValidPendingProposal(statement: String, confidence: Float): Boolean =
        statement.isNotBlank() && confidence.isFinite() && confidence in 0f..1f

    fun canAcceptPendingUpdate(
        insightStatus: String,
        proposalStatus: String,
        proposalFingerprint: String,
        evidenceMessageIds: Collection<Long>,
        liveEvidenceCount: Int
    ): Boolean =
        insightStatus == "active" &&
            proposalStatus == "pending" &&
            evidenceMessageIds.isNotEmpty() &&
            evidenceMessageIds.all { it > 0L } &&
            evidenceMessageIds.distinct().size == evidenceMessageIds.size &&
            liveEvidenceCount == evidenceMessageIds.size &&
            proposalFingerprint == evidenceMessageIds.sorted().joinToString(",")
}
