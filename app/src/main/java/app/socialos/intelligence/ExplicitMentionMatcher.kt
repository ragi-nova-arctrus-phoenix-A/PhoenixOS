package app.socialos.intelligence

import app.socialos.data.SocialMessage
import java.util.Locale

/** A locally known name/alias for an already-confirmed person identity. */
internal data class ExplicitMentionAlias(
    val contactId: String,
    val alias: String
)

/** Exact, message-attributed mention; it is activity evidence, not proof of a relationship. */
internal data class ExplicitMentionMatch(
    val messageId: Long,
    val conversationKey: String,
    val authorContactId: String,
    val mentionedContactId: String,
    val matchedAlias: String,
    val startOffset: Int,
    val endOffset: Int
)

/**
 * Conservative name-only mention matching.
 *
 * Ambiguous aliases (the same normalised label assigned to multiple people) are
 * discarded. Matching uses Unicode letter/number boundaries, never fuzzy matching,
 * and never treats the message author as mentioning themselves. The caller must
 * supply the author identity from an explicitly confirmed sender-to-person link.
 */
internal object ExplicitMentionMatcher {
    private data class SafeAlias(val contactId: String, val alias: String)

    fun find(
        message: SocialMessage,
        authorContactId: String,
        aliases: Collection<ExplicitMentionAlias>
    ): List<ExplicitMentionMatch> {
        if (message.id <= 0L || message.conversationKey.isBlank() ||
            authorContactId.isBlank() || message.body.isBlank()
        ) return emptyList()

        val safeAliases = aliases.asSequence()
            .filter { it.contactId.isNotBlank() && it.contactId != authorContactId }
            .map { it.copy(alias = it.alias.trim()) }
            .filter { it.alias.length in 2..64 && it.alias.any(Char::isLetterOrDigit) }
            .groupBy { it.alias.lowercase(Locale.ROOT) }
            .values
            // If one label could refer to more than one person, do not guess.
            .filter { group -> group.map { it.contactId }.distinct().size == 1 }
            .map { group -> SafeAlias(group.first().contactId, group.first().alias) }
            .sortedByDescending { it.alias.length }

        if (safeAliases.isEmpty()) return emptyList()

        val matches = safeAliases.flatMap { candidate ->
            val pattern = Regex(
                "(?iu)(?<![\\\\p{L}\\\\p{N}_])${Regex.escape(candidate.alias)}(?![\\\\p{L}\\\\p{N}_])"
            )
            pattern.findAll(message.body).map { found ->
                ExplicitMentionMatch(
                    messageId = message.id,
                    conversationKey = message.conversationKey,
                    authorContactId = authorContactId,
                    mentionedContactId = candidate.contactId,
                    matchedAlias = found.value,
                    startOffset = found.range.first,
                    endOffset = found.range.last + 1
                )
            }.toList()
        }.sortedWith(compareBy<ExplicitMentionMatch> { it.startOffset }
            .thenByDescending { it.endOffset - it.startOffset })

        // Prefer the longest match at a position and suppress overlapping aliases
        // (for example, "Sam" inside "Samira") so one phrase is not double-counted.
        val accepted = mutableListOf<ExplicitMentionMatch>()
        matches.forEach { candidate ->
            if (accepted.none { existing ->
                    candidate.startOffset < existing.endOffset &&
                        existing.startOffset < candidate.endOffset
                }
            ) accepted += candidate
        }
        return accepted.sortedBy { it.startOffset }
    }
}
