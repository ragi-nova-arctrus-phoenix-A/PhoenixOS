package app.socialos.intelligence

import app.socialos.data.SocialMessage
import java.util.Locale

/**
 * A conservative, message-attributed explicit mention.
 *
 * Only an @handle token can create a candidate. Display names, shared group
 * membership, reply order and outgoing messages are never treated as mentions.
 * A token matching more than one person's confirmed alias is reported as
 * ambiguous and deliberately has no resolved contact ID.
 */
data class ExplicitMentionEvidence(
    val messageId: Long,
    val conversationKey: String,
    val authorLabel: String,
    val token: String,
    val matchedAlias: String?,
    val mentionedContactId: String?,
    val ambiguousContactIds: Set<String>,
    val observedAt: Long
) {
    val isResolved: Boolean get() = mentionedContactId != null
}

/** A user-confirmed alias scoped to a canonical person identity. */
data class ConfirmedMentionAlias(
    val contactId: String,
    val alias: String
)

object ExplicitMentionEvidenceDetector {
    private val mentionToken = Regex("(?<![\\p{L}\\p{N}_.])@([\\p{L}\\p{N}_-][\\p{L}\\p{N}_.-]{0,62}[\\p{L}\\p{N}_-])")

    /**
     * Detects only exact @alias tokens in incoming archived messages.
     * Alias matching is case-insensitive and Unicode-aware. Duplicate aliases
     * for the same person collapse; aliases shared by different people remain
     * ambiguous so a caller can request user review instead of guessing.
     */
    fun detect(
        messages: List<SocialMessage>,
        aliases: List<ConfirmedMentionAlias>
    ): List<ExplicitMentionEvidence> {
        val aliasesByKey = aliases.asSequence()
            .filter { it.contactId.isNotBlank() && it.alias.isNotBlank() }
            .map { it.alias.trim().removePrefix("@") to it.contactId.trim() }
            .filter { (alias, _) -> alias.length in 2..64 && mentionToken.matches("@$alias") }
            .groupBy({ it.first.lowercase(Locale.ROOT) }, { it.second })
            .mapValues { (_, ids) -> ids.distinct().toSet() }

        return messages.asSequence()
            .filter { it.id > 0L && it.conversationKey.isNotBlank() && !it.isOutgoing && it.body.isNotBlank() }
            .flatMap { message ->
                mentionToken.findAll(message.body).mapNotNull { match ->
                    val token = match.groupValues[1]
                    val candidates = aliasesByKey[token.lowercase(Locale.ROOT)].orEmpty()
                    if (candidates.isEmpty()) return@mapNotNull null
                    ExplicitMentionEvidence(
                        messageId = message.id,
                        conversationKey = message.conversationKey,
                        authorLabel = message.sender,
                        token = token,
                        matchedAlias = token,
                        mentionedContactId = candidates.singleOrNull(),
                        ambiguousContactIds = if (candidates.size > 1) candidates else emptySet(),
                        observedAt = message.receivedAt
                    )
                }
            }
            .distinctBy { listOf(it.messageId.toString(), it.token.lowercase(Locale.ROOT), it.mentionedContactId.orEmpty(), it.ambiguousContactIds.sorted().joinToString()) }
            .toList()
    }
}
