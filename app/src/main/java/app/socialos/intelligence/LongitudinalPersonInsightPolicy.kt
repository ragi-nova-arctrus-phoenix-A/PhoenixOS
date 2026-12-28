package app.socialos.intelligence

import app.socialos.data.PersonInsight
import app.socialos.data.PersonInsightEvidence
import java.util.Locale

/**
 * Conservatively associates a new machine observation with an existing claim only
 * when the category and subject overlap and the new wording explicitly signals a
 * temporal/polarity change. Unrelated preferences and plans remain independent.
 */
internal object LongitudinalPersonInsightPolicy {
    data class ReconciledDraft(
        val draft: LocalPersonInsightAnalyzer.Draft,
        val isLongitudinalUpdate: Boolean
    )

    private val trackedCategories = setOf(
        "preference",
        "communication preference",
        "plan or commitment",
        "milestone"
    )

    private val stopWords = setOf(
        "a", "an", "and", "are", "as", "at", "be", "been", "being", "but",
        "by", "for", "from", "has", "have", "had", "he", "her", "hers",
        "him", "his", "i", "in", "into", "is", "it", "its", "me", "my",
        "of", "on", "or", "our", "ours", "she", "that", "the", "their",
        "theirs", "them", "they", "this", "to", "was", "we", "were",
        "with", "you", "your", "yours", "person", "prefers", "prefer",
        "preference", "likes", "like", "enjoys", "enjoy", "wants", "want",
        "plans", "plan", "planning", "will", "would", "going", "go", "goes",
        "used", "now", "currently", "previously", "before", "after",
        "anymore", "longer", "morning", "afternoon", "evening", "night", "daily", "weekly", "no", "not", "never", "does", "doesnt",
        "dont", "didnt", "isnt", "wasnt", "cant", "cannot", "wont"
    )

    private val changePhrases = listOf(
        "no longer", "not anymore", "anymore", "used to", "instead",
        "rather than", "changed", "change of", "stopped", "started",
        "cancelled", "canceled", "postponed", "rescheduled", "switched",
        "now", "currently", "previously", "no longer", "decided to",
        "changed their mind", "different plan"
    )

    private val polarityTerms = setOf(
        "no", "not", "never", "doesnt", "dont", "didnt", "isnt",
        "wasnt", "cant", "cannot", "wont", "dislike", "avoid", "stopped"
    )

    fun reconcile(
        drafts: List<LocalPersonInsightAnalyzer.Draft>,
        existingInsights: List<PersonInsight>
    ): List<ReconciledDraft> {
        val claimedExistingIds = mutableSetOf<String>()
        val candidates = existingInsights.filter {
            it.category.lowercase(Locale.ROOT) in trackedCategories
        }
        return drafts.map { draft ->
            val candidate = draft.insight
            val sameClaim = candidates.asSequence()
                .filter { it.contactId == candidate.contactId && it.category.equals(candidate.category, ignoreCase = true) }
                .filter { it.insightId !in claimedExistingIds }
                .mapNotNull { existing ->
                    val exactClaim = normalize(existing.statement) == normalize(candidate.statement)
                    val score = when {
                        exactClaim -> 1f
                        existing.status == "active" -> sameClaimScore(existing.statement, candidate.statement)
                        else -> null
                    }
                    score?.let { existing to it }
                }
                .sortedWith(
                    compareByDescending<Pair<PersonInsight, Float>> { it.second }
                        .thenBy { if (it.first.status == "active") 0 else 1 }
                        .thenByDescending { it.first.updatedAt }
                )
                .firstOrNull()
                ?.first

            // Exact/near-identical claims keep their existing identity, including legacy
            // category-scoped IDs. A dismissed exact claim must not reappear under a new ID.
            val match = sameClaim ?: candidates.asSequence()
                .filter {
                    it.contactId == candidate.contactId &&
                        it.category.equals(candidate.category, ignoreCase = true) &&
                        it.status == "active" &&
                        it.insightId !in claimedExistingIds
                }
                .mapNotNull { existing ->
                    evolutionScore(existing.statement, candidate.statement)?.let { score -> existing to score }
                }
                .sortedWith(
                    compareByDescending<Pair<PersonInsight, Float>> { it.second }
                        .thenByDescending { it.first.updatedAt }
                )
                .firstOrNull()
                ?.first

            if (match == null) {
                ReconciledDraft(draft, false)
            } else {
                claimedExistingIds += match.insightId
                val mapped = draft.copy(
                    // A paraphrase is evidence for the existing canonical claim, not a
                    // wording revision. Keep the stored statement stable unless this is
                    // an explicit temporal/polarity evolution requiring review.
                    insight = candidate.copy(
                        insightId = match.insightId,
                        statement = if (sameClaim != null) match.statement else candidate.statement
                    ),
                    evidence = draft.evidence.map { it.copy(insightId = match.insightId) }
                )
                ReconciledDraft(mapped, sameClaim == null)
            }
        }
    }

    private fun sameClaimScore(previous: String, current: String): Float? {
        val oldText = normalize(previous)
        val newText = normalize(current)
        if (oldText.isBlank() || newText.isBlank()) return null
        if (oldText == newText) return 1f
        val oldTerms = subjectTerms(oldText)
        val newTerms = subjectTerms(newText)
        if (oldTerms.isEmpty() || newTerms.isEmpty()) return null
        val union = oldTerms union newTerms
        val overlap = (oldTerms intersect newTerms).size.toFloat() / union.size.toFloat()
        if (overlap < 0.80f || polarity(oldText) != polarity(newText)) return null
        return overlap
    }

    private fun evolutionScore(previous: String, current: String): Float? {
        val oldText = normalize(previous)
        val newText = normalize(current)
        if (oldText.isBlank() || newText.isBlank() || oldText == newText) return null

        val oldTerms = subjectTerms(oldText)
        val newTerms = subjectTerms(newText)
        if (oldTerms.isEmpty() || newTerms.isEmpty()) return null
        val shared = oldTerms intersect newTerms
        if (shared.isEmpty()) return null
        val overlap = shared.size.toFloat() / minOf(oldTerms.size, newTerms.size).toFloat()
        if (overlap < 0.34f) return null

        val polarityChanged = polarity(oldText) != polarity(newText) &&
            (polarity(oldText).isNotEmpty() || polarity(newText).isNotEmpty())
        val explicitTemporalChange = changePhrases.any { phrase ->
            newText.contains(phrase) && !oldText.contains(phrase)
        }
        if (!polarityChanged && !explicitTemporalChange) return null
        return overlap + if (polarityChanged) 0.25f else 0f
    }

    private fun normalize(value: String): String = value
        .lowercase(Locale.ROOT)
        .replace("doesn't", "does not")
        .replace("don't", "do not")
        .replace("didn't", "did not")
        .replace("isn't", "is not")
        .replace("wasn't", "was not")
        .replace("can't", "cannot")
        .replace("won't", "will not")
        .replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")

    private fun subjectTerms(value: String): Set<String> =
        value.split(' ').filter { it.length > 1 && it !in stopWords }.toSet()

    private fun polarity(value: String): Set<String> =
        value.split(' ').filter { it in polarityTerms }.toSet()
}
