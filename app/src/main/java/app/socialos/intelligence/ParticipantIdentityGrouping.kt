package app.socialos.intelligence

import app.socialos.data.ContactIdentity
import app.socialos.data.ParticipantCandidate
import java.text.Normalizer
import java.util.Locale

/**
 * A conservative cross-chat alias cluster. This is a suggestion, never an identity merge:
 * the user must confirm the whole cluster before any canonical links are written.
 */
internal data class ParticipantIdentityGroupSuggestion(
    val normalizedLabel: String,
    val senderLabel: String,
    val candidates: List<ParticipantCandidate>,
    val matchingContactId: String?
) {
    val conversationCount: Int
        get() = candidates.map { it.conversationKey }.distinct().size

    val messageCount: Int
        get() = candidates.sumOf { it.messageCount }
}

internal fun normalizeParticipantIdentityLabel(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")

internal fun suggestParticipantIdentityGroups(
    candidates: List<ParticipantCandidate>,
    contacts: List<ContactIdentity>
): List<ParticipantIdentityGroupSuggestion> {
    val excluded = setOf(
        "you", "me", "self", "unknown", "admin", "administrator",
        "member", "participant", "deleted account", "unknown sender"
    )
    val contactByName = contacts.groupBy { normalizeParticipantIdentityLabel(it.displayName) }
    return candidates.asSequence()
        .filter { it.linkedContactId == null && it.conversationKey.isNotBlank() && it.senderLabel.isNotBlank() }
        .groupBy { normalizeParticipantIdentityLabel(it.senderLabel) }
        .asSequence()
        .filter { (normalized, rows) ->
            normalized.length >= 5 &&
                normalized !in excluded &&
                normalized.split(' ').count { it.isNotBlank() } >= 2 &&
                rows.map { it.conversationKey }.distinct().size >= 2
        }
        .filter { (normalized, _) -> contactByName[normalized].orEmpty().size <= 1 }
        .map { (normalized, rows) ->
            val matchingContacts = contactByName[normalized].orEmpty()
            ParticipantIdentityGroupSuggestion(
                normalizedLabel = normalized,
                senderLabel = rows.first().senderLabel.trim(),
                candidates = rows.distinctBy { it.conversationKey to it.senderLabel },
                matchingContactId = matchingContacts.singleOrNull()?.contactId
            )
        }
        .sortedWith(
            compareByDescending<ParticipantIdentityGroupSuggestion> { it.conversationCount }
                .thenByDescending { it.messageCount }
                .thenBy { it.senderLabel.lowercase(Locale.ROOT) }
        )
        .toList()
}
