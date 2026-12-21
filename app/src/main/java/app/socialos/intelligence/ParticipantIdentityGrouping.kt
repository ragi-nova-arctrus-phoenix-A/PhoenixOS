package app.socialos.intelligence

import app.socialos.data.ContactIdentity
import app.socialos.data.ParticipantCandidate
import java.text.Normalizer
import java.util.Locale

/**
 * A conservative cross-chat alias cluster. Name-only matches require user confirmation;
 * only unique exact phone/email matches are eligible for automatic linking.
 */
internal data class ParticipantIdentityGroupSuggestion(
    val normalizedLabel: String,
    val senderLabel: String,
    val candidates: List<ParticipantCandidate>,
    val matchingContactId: String?,
    val matchReason: String
) {
    val conversationCount: Int
        get() = candidates.map { it.conversationKey }.distinct().size

    val messageCount: Int
        get() = candidates.sumOf { it.messageCount }

    /** Evidence labels describe the source, not a probability of identity. */
    val evidenceStrength: String
        get() = when {
            matchReason.startsWith("Exact phone-number") || matchReason.startsWith("Exact email-address") ->
                "Strong · exact phone/email match"
            matchReason.startsWith("Consistent with") ->
                "Strong · consistent confirmed link"
            matchReason.startsWith("Exact normalised full-name") ->
                "Corroborated · exact saved name"
            conversationCount >= 4 -> "Strong · repeated across conversations"
            conversationCount >= 2 -> "Corroborated · repeated sender label"
            else -> "Limited · single conversation"
        }

    /** Deterministic ordering only; never shown as a confidence percentage. */
    val rankingScore: Int
        get() {
            val sourceWeight = when {
                matchReason.startsWith("Exact phone-number") || matchReason.startsWith("Exact email-address") -> 150
                matchReason.startsWith("Consistent with") -> 140
                matchReason.startsWith("Exact normalised full-name") -> 120
                else -> 0
            }
            return sourceWeight + conversationCount * 10 + messageCount.coerceAtMost(100) / 20
        }
}

internal fun normalizeParticipantIdentityLabel(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")

private fun linkedOwners(rows: List<ParticipantCandidate>): Set<String> =
    rows.mapNotNull { it.linkedContactId?.takeIf(String::isNotBlank) }.toSet()

private fun resolveOwner(
    linked: Set<String>,
    saved: Set<String>
): String? {
    // Different canonical owners already attached to the same exact identifier are a conflict.
    if (linked.size > 1 || saved.size > 1) return null
    val linkedOwner = linked.singleOrNull()
    val savedOwner = saved.singleOrNull()
    if (linkedOwner != null && savedOwner != null && linkedOwner != savedOwner) return null
    return linkedOwner ?: savedOwner
}

internal fun suggestParticipantIdentityGroups(
    candidates: List<ParticipantCandidate>,
    contacts: List<ContactIdentity>
): List<ParticipantIdentityGroupSuggestion> {
    val excluded = setOf(
        "you", "me", "self", "unknown", "admin", "administrator",
        "member", "participant", "deleted account", "unknown sender"
    )
    val usable = candidates.filter {
        it.conversationKey.isNotBlank() && it.senderLabel.isNotBlank()
    }
    val unlinked = usable.filter { it.linkedContactId == null }
    val contactByName = contacts.groupBy { normalizeParticipantIdentityLabel(it.displayName) }

    val nameGroups = unlinked.asSequence()
        .groupBy { normalizeParticipantIdentityLabel(it.senderLabel) }
        .asSequence()
        .filter { (label, _) ->
            label.length >= 5 &&
                label !in excluded &&
                label.split(' ').count { it.isNotBlank() } >= 2
        }
        .filter { (_, rows) -> normalizeEmailIdentity(rows.first().senderLabel) == null }
        .filter { (normalized, rows) ->
            rows.map { it.conversationKey }.distinct().size >= 2 ||
                contactByName[normalized].orEmpty().map { it.contactId }.distinct().size == 1
        }
        .mapNotNull { (normalized, rows) ->
            val distinctRows = rows.distinctBy { it.conversationKey to it.senderLabel }
            if (distinctRows.map { it.conversationKey }.distinct().size < 2 &&
                contactByName[normalized].orEmpty().map { it.contactId }.distinct().size != 1
            ) return@mapNotNull null
            val allRowsForLabel = usable.filter {
                normalizeParticipantIdentityLabel(it.senderLabel) == normalized
            }
            val savedOwners = contactByName[normalized].orEmpty().map { it.contactId }.toSet()
            val owner = resolveOwner(linkedOwners(allRowsForLabel), savedOwners)
            // If owners conflict, do not silently split one exact sender identity across people.
            if (linkedOwners(allRowsForLabel).size > 1 || savedOwners.size > 1 ||
                (linkedOwners(allRowsForLabel).isNotEmpty() && savedOwners.isNotEmpty() && owner == null)
            ) return@mapNotNull null
            val matchingContact = owner
            ParticipantIdentityGroupSuggestion(
                normalizedLabel = "name:$normalized",
                senderLabel = distinctRows.first().senderLabel.trim(),
                candidates = distinctRows,
                matchingContactId = matchingContact,
                matchReason = when {
                    matchingContact != null && linkedOwners(allRowsForLabel).isNotEmpty() ->
                        "Consistent with an identity already linked in another conversation."
                    matchingContact != null ->
                        "Exact normalised full-name match with one saved person."
                    else ->
                        "The same normalised full sender name appears in multiple conversations."
                }
            )
        }
        .toList()

    val nameGroupedRows = nameGroups.flatMap { it.candidates }
        .map { it.conversationKey to it.senderLabel }.toSet()

    val phoneOwners = contacts.flatMap { contact ->
        contact.phoneNumbers.split(Regex("[\\n,;]+"))
            .mapNotNull { raw -> normalizePhoneIdentity(raw)?.let { it to contact.contactId } }
    }.groupBy({ it.first }, { it.second })
    val phoneGroups = unlinked.asSequence()
        .filter { (it.conversationKey to it.senderLabel) !in nameGroupedRows }
        .filter { normalizeEmailIdentity(it.senderLabel) == null }
        .mapNotNull { candidate -> normalizePhoneIdentity(candidate.senderLabel)?.let { it to candidate } }
        .groupBy({ it.first }, { it.second })
        .asSequence()
        .mapNotNull { (digits, rows) ->
            val allRows = usable.filter { normalizePhoneIdentity(it.senderLabel) == digits }
            val linked = linkedOwners(allRows)
            val saved = phoneOwners[digits].orEmpty().toSet()
            val owner = resolveOwner(linked, saved) ?: return@mapNotNull null
            if (linked.size > 1 || saved.size > 1) return@mapNotNull null
            val distinctRows = rows.distinctBy { it.conversationKey to it.senderLabel }
            ParticipantIdentityGroupSuggestion(
                normalizedLabel = "phone:$digits",
                senderLabel = distinctRows.first().senderLabel.trim(),
                candidates = distinctRows,
                matchingContactId = owner,
                matchReason = if (linked.isNotEmpty()) {
                    "Consistent with the person already linked to this exact phone number."
                } else {
                    "Exact phone-number match with one saved address-book person."
                }
            )
        }
        .toList()

    val phoneGroupedRows = phoneGroups.flatMap { it.candidates }
        .map { it.conversationKey to it.senderLabel }.toSet()
    val emailOwners = contacts.flatMap { contact ->
        contact.emailAddresses.split(Regex("[\\n,;]+"))
            .mapNotNull { raw -> normalizeEmailIdentity(raw)?.let { it to contact.contactId } }
    }.groupBy({ it.first }, { it.second })
    val emailGroups = unlinked.asSequence()
        .filter { (it.conversationKey to it.senderLabel) !in nameGroupedRows }
        .filter { (it.conversationKey to it.senderLabel) !in phoneGroupedRows }
        .mapNotNull { candidate -> normalizeEmailIdentity(candidate.senderLabel)?.let { it to candidate } }
        .groupBy({ it.first }, { it.second })
        .asSequence()
        .mapNotNull { (email, rows) ->
            val allRows = usable.filter { normalizeEmailIdentity(it.senderLabel) == email }
            val linked = linkedOwners(allRows)
            val saved = emailOwners[email].orEmpty().toSet()
            val owner = resolveOwner(linked, saved) ?: return@mapNotNull null
            if (linked.size > 1 || saved.size > 1) return@mapNotNull null
            val distinctRows = rows.distinctBy { it.conversationKey to it.senderLabel }
            ParticipantIdentityGroupSuggestion(
                normalizedLabel = "email:$email",
                senderLabel = distinctRows.first().senderLabel.trim(),
                candidates = distinctRows,
                matchingContactId = owner,
                matchReason = if (linked.isNotEmpty()) {
                    "Consistent with the person already linked to this exact email address."
                } else {
                    "Exact email-address match with one saved address-book person."
                }
            )
        }
        .toList()

    return (nameGroups + phoneGroups + emailGroups)
        .sortedWith(
            compareByDescending<ParticipantIdentityGroupSuggestion> { it.rankingScore }
                .thenByDescending { it.conversationCount }
                .thenByDescending { it.messageCount }
                .thenBy { it.senderLabel.lowercase(Locale.ROOT) }
        )
}

internal fun normalizePhoneIdentity(value: String): String? =
    value.filter(Char::isDigit).takeIf { it.length in 7..15 }

internal fun normalizeEmailIdentity(value: String): String? {
    val normalized = value.trim().lowercase(Locale.ROOT)
    val valid = normalized.length <= 254 &&
        Regex("""^[^\s@]+@[^\s@]+\.[^\s@]+$""").matches(normalized)
    return normalized.takeIf { valid }
}


/** Exact phone/email ownership is deterministic enough to link automatically; names alone are not. */
internal fun canAutomaticallyLinkParticipantGroup(
    suggestion: ParticipantIdentityGroupSuggestion
): Boolean {
    if (suggestion.matchingContactId.isNullOrBlank()) return false
    val reason = suggestion.matchReason.lowercase(Locale.ROOT)
    return reason.contains("exact phone-number") ||
        reason.contains("exact phone number") ||
        reason.contains("exact email-address") ||
        reason.contains("exact email address")
}

internal fun isUsableProvisionalPersonLabel(senderLabel: String): Boolean {
    val normalized = normalizeParticipantIdentityLabel(senderLabel)
    return normalized.isNotBlank() && normalized !in setOf(
        "you", "me", "self", "unknown", "admin", "administrator",
        "member", "participant", "deleted account", "unknown sender"
    )
}

internal data class ParticipantIdentityOrganizationPlan(
    val automaticGroups: List<ParticipantIdentityGroupSuggestion>,
    val reviewGroups: List<ParticipantIdentityGroupSuggestion>,
    val provisionalCandidates: List<ParticipantCandidate>
)

/**
 * Plan import-time People organisation without fuzzy merging:
 * exact phone/email matches can attach to one saved person; ambiguous name groups
 * wait for one simple confirmation; otherwise create a separate provisional person card.
 */
internal fun planParticipantIdentityOrganization(
    conversationKey: String,
    candidates: List<ParticipantCandidate>,
    contacts: List<ContactIdentity>
): ParticipantIdentityOrganizationPlan {
    val suggestions = suggestParticipantIdentityGroups(candidates, contacts)
    val automatic = suggestions.filter(::canAutomaticallyLinkParticipantGroup)
    val review = suggestions.filterNot(::canAutomaticallyLinkParticipantGroup)
    val protectedRows = suggestions.flatMap { it.candidates }
        .map { it.conversationKey to it.senderLabel }
        .toSet()
    val provisional = candidates.asSequence()
        .filter { it.conversationKey == conversationKey && it.linkedContactId == null }
        .filter { (it.conversationKey to it.senderLabel) !in protectedRows }
        .filter { isUsableProvisionalPersonLabel(it.senderLabel) }
        .distinctBy { it.conversationKey to it.senderLabel }
        .toList()
    return ParticipantIdentityOrganizationPlan(automatic, review, provisional)
}
