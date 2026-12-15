package app.socialos.data

/** Fail-closed rules for user review of locally generated person insights. */
internal const val MAX_PERSON_INSIGHT_HISTORY_PER_INSIGHT = 50

internal object PersonInsightReviewPolicy {
    fun canDismiss(targetStatus: String, statement: String): Boolean =
        targetStatus == "dismissed" && statement.isNotBlank()

    fun canConfirm(statement: String): Boolean = statement.isNotBlank()

    fun shouldDismissPendingProposal(reviewSucceeded: Boolean, targetStatus: String): Boolean =
        reviewSucceeded && targetStatus == "dismissed"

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
