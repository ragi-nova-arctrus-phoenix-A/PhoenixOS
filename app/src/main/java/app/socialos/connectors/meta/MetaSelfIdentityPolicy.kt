package app.socialos.connectors.meta

import java.text.Normalizer
import java.util.Locale

/** Uses explicit selections, prior confirmations, or one unique exact match to the saved identity. */
internal object MetaSelfIdentityPolicy {
    fun resolveSelfLabels(
        participantLabels: Collection<String>,
        previouslyConfirmedSelfLabels: Collection<String>,
        selectedSelfSender: String,
        savedIdentityName: String = ""
    ): Set<String> {
        fun uniqueMatches(keys: Set<String>): Set<String> = keys.mapNotNull { key ->
            participantLabels
                .filter { normalize(it).isNotBlank() && normalize(it) == key }
                .distinct()
                .singleOrNull()
        }.toSet()

        // A current explicit choice is authoritative on its own. Never combine it
        // with older aliases, and never fall back when the selected label is absent.
        if (selectedSelfSender.isNotBlank()) {
            val selectedKey = normalize(selectedSelfSender)
            return if (selectedKey.isBlank()) emptySet() else uniqueMatches(setOf(selectedKey))
        }

        val previousKeys = previouslyConfirmedSelfLabels
            .map(::normalize)
            .filter(String::isNotBlank)
            .toSet()
        val participantKeys = participantLabels.map(::normalize).filter(String::isNotBlank).toSet()
        // If an old alias is present but ambiguous, suppress the saved-name fallback:
        // ambiguity is not the same as an absent alias.
        if (previousKeys.any { it in participantKeys }) return uniqueMatches(previousKeys)
        if (savedIdentityName.isBlank()) return emptySet()
        val savedKey = normalize(savedIdentityName)
        val exactMatches = participantLabels
            .filter { normalize(it).isNotBlank() && normalize(it) == savedKey }
            .distinct()
        return exactMatches.singleOrNull()?.let { setOf(it) } ?: emptySet()
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace(Regex("[\\u200B-\\u200F\\uFEFF]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}
