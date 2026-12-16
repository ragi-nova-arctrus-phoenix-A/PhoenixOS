package app.socialos.intelligence

/** Evidence-fingerprint gate that prevents unchanged or already-kept proposals from resurfacing. */
object PersonInsightUpdatePolicy {
    fun fingerprint(messageIds: Collection<Long>): String =
        messageIds.asSequence().filter { it > 0L }.distinct().sorted().joinToString(",")

    fun shouldCreateProposal(
        currentEvidenceIds: Collection<Long>,
        proposedEvidenceIds: Collection<Long>,
        previousProposalFingerprint: String?
    ): Boolean {
        val current = fingerprint(currentEvidenceIds)
        val proposed = fingerprint(proposedEvidenceIds)
        return proposed.isNotBlank() && proposed != current && proposed != previousProposalFingerprint
    }
}
