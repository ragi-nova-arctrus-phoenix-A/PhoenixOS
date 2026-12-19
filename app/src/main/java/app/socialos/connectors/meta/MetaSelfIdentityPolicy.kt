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
        val explicitKeys = buildSet {
            previouslyConfirmedSelfLabels.forEach { add(normalize(it)) }
            if (selectedSelfSender.isNotBlank()) add(normalize(selectedSelfSender))
        }.filter(String::isNotBlank).toSet()

        val explicitMatches = explicitKeys.mapNotNull { key ->
            participantLabels
                .filter { normalize(it).isNotBlank() && normalize(it) == key }
                .distinct()
                .singleOrNull()
        }.toSet()
        if (selectedSelfSender.isNotBlank() || explicitMatches.isNotEmpty()) return explicitMatches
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
