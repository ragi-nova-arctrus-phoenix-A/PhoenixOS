package app.socialos.data

/** Conservative validation shared by the local relationship-candidate pipeline and review actions. */
object RelationshipSuggestionPolicy {
    /** Compares only the identity-bearing sender mapping, ignoring display-name/order changes. */
    fun sameSenderMappings(expected: List<LinkedParticipant>, current: List<LinkedParticipant>): Boolean {
        fun snapshot(items: List<LinkedParticipant>): Map<Pair<String, String>, String> =
            items.associate { (it.conversationKey to it.senderLabel) to it.contactId }
        return snapshot(expected) == snapshot(current)
    }

    fun normalizedPair(firstId: String, secondId: String): Pair<String, String>? {
        if (firstId.isBlank() || secondId.isBlank() || firstId == secondId) return null
        return if (firstId <= secondId) firstId to secondId else secondId to firstId
    }

    fun isValidCandidate(
        personAId: String,
        personBId: String,
        relationshipLabel: String,
        rationale: String,
        evidenceMessageIds: List<Long>,
        evidenceAuthorContactIds: List<String>
    ): Boolean {
        return normalizedPair(personAId, personBId) != null &&
            personAId.length <= 128 && personBId.length <= 128 &&
            relationshipLabel.isNotBlank() && relationshipLabel.length <= 48 &&
            rationale.isNotBlank() && rationale.length <= 220 &&
            evidenceMessageIds.size in 2..20 &&
            evidenceMessageIds.all { it > 0L } &&
            evidenceMessageIds.distinct().size == evidenceMessageIds.size &&
            evidenceAuthorContactIds.size == evidenceMessageIds.size &&
            evidenceAuthorContactIds.distinct().size >= 2 &&
            evidenceAuthorContactIds.all { it == personAId || it == personBId }
    }
}
