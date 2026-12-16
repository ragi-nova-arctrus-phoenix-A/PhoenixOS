package app.socialos.connectors.whatsapp

import java.text.Normalizer
import java.util.Locale

/**
 * Reuses only sender labels that the user previously confirmed as their own.
 * A match is suggested only when exactly one incoming sender label qualifies.
 */
internal object WhatsAppSelfIdentityMatcher {
    fun findConfirmedSelfSender(
        incomingSenderLabels: Collection<String>,
        previouslyConfirmedSelfSenderLabels: Collection<String>,
        preferredIdentityName: String?
    ): String? {
        val knownSelfLabels = buildSet {
            previouslyConfirmedSelfSenderLabels.forEach { add(normalize(it)) }
            preferredIdentityName?.takeIf { it.isNotBlank() }?.let { add(normalize(it)) }
        }.filter(String::isNotBlank).toSet()
        if (knownSelfLabels.isEmpty()) return null

        return incomingSenderLabels
            .distinct()
            .filter { normalize(it).isNotBlank() && normalize(it) in knownSelfLabels }
            .singleOrNull()
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace(Regex("[\\u200B-\\u200F\\uFEFF]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}
