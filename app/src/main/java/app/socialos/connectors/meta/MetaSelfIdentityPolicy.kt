package app.socialos.connectors.meta

import java.text.Normalizer
import java.util.Locale

/** Resolves only participant labels explicitly selected now or previously confirmed by the user. */
internal object MetaSelfIdentityPolicy {
    fun resolveSelfLabels(
        participantLabels: Collection<String>,
        previouslyConfirmedSelfLabels: Collection<String>,
        selectedSelfSender: String,
        savedIdentityName: String = ""
    ): Set<String> {
        val confirmedKeys = buildSet {
            previouslyConfirmedSelfLabels.forEach { add(normalize(it)) }
            if (selectedSelfSender.isNotBlank()) {
                add(normalize(selectedSelfSender))
            } else if (isEmpty() && savedIdentityName.isNotBlank()) {
                add(normalize(savedIdentityName))
            }
        }.filter(String::isNotBlank).toSet()

        if (confirmedKeys.isEmpty()) return emptySet()
        return participantLabels
            .filter { normalize(it).isNotBlank() && normalize(it) in confirmedKeys }
            .toSet()
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace(Regex("[\\u200B-\\u200F\\uFEFF]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}
