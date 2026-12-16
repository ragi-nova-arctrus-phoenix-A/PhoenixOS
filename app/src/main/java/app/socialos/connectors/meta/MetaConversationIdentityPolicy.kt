package app.socialos.connectors.meta

import java.security.MessageDigest
import java.util.Locale

/**
 * Creates a stable local conversation key from the user-selected source document identity.
 * A thread's title and participants are descriptive metadata, not a safe unique identifier.
 */
internal object MetaConversationIdentityPolicy {
    fun createConversationKey(
        platform: String,
        sourceIdentity: String,
        title: String,
        participants: Collection<String>
    ): String {
        val normalizedPlatform = platform.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9-]+"), "-")
            .trim('-')
        require(normalizedPlatform.isNotBlank()) { "A supported platform is required." }
        require(sourceIdentity.isNotBlank()) { "A stable selected-source identity is required." }

        // Keep descriptive fields in the digest as a consistency check, while the source
        // identity distinguishes same-named threads and duplicate participant sets.
        val canonicalParticipants = participants
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter(String::isNotBlank)
            .sorted()
            .joinToString("|")
        val digestInput = listOf(
            normalizedPlatform,
            sourceIdentity.trim(),
            title.trim().lowercase(Locale.ROOT),
            canonicalParticipants
        ).joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(digestInput.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "$normalizedPlatform:$digest"
    }
}
