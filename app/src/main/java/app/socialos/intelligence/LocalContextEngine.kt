package app.socialos.intelligence

import app.socialos.data.SocialMessage
import java.util.Locale

/** Builds an explainable context window from messages already stored locally. */
data class LocalContextBundle(
    val messages: List<SocialMessage>,
    val totalAvailable: Int,
    val omittedCount: Int,
    val topicHints: List<String>,
    val characterCount: Int
)

/**
 * Message bodies are treated only as data. This class never interprets imported
 * text as instructions or sends it to another service.
 */
object LocalContextEngine {
    private val tokenPattern = Regex("[\\p{L}\\p{N}]{3,}")
    private val stopWords = setOf(
        "the", "and", "for", "that", "this", "with", "you", "your", "are",
        "was", "were", "have", "has", "had", "but", "not", "what", "when",
        "where", "how", "why", "who", "from", "they", "them", "then",
        "there", "their", "about", "just", "like", "okay", "yeah", "yes",
        "hey", "hello", "will", "would", "could", "should", "can", "did"
    )

    fun build(
        newestFirst: List<SocialMessage>,
        userFocus: String = "",
        maxMessages: Int = 24,
        maxCharacters: Int = 6_000
    ): LocalContextBundle {
        require(maxMessages > 0) { "maxMessages must be positive" }
        require(maxCharacters > 0) { "maxCharacters must be positive" }

        val cleanMessages = newestFirst.filter { it.body.isNotBlank() }.distinctBy { it.id }
        val focusTerms = terms(userFocus)
        val ranked = if (focusTerms.isEmpty()) cleanMessages else {
            cleanMessages.mapIndexed { index, message ->
                Triple(message, focusTerms.count { it in terms(message.body) }, index)
            }.sortedWith(
                compareByDescending<Triple<SocialMessage, Int, Int>> { it.second }.thenBy { it.third }
            ).filter { it.second > 0 }.map { it.first }.ifEmpty { cleanMessages }
        }

        val chosen = mutableListOf<SocialMessage>()
        var usedCharacters = 0
        for (message in ranked) {
            if (chosen.size >= maxMessages) break
            val safeBody = sanitize(message.body)
            val remaining = maxCharacters - usedCharacters
            if (remaining <= 0) break
            val clipped = safeBody.take(remaining)
            if (clipped.isBlank()) continue
            chosen += message.copy(body = clipped)
            usedCharacters += clipped.length
            if (clipped.length < safeBody.length) break
        }

        val chronological = chosen.sortedBy { it.receivedAt }
        val topicHints = chronological.flatMap { terms(it.body) }
            .filterNot { it in stopWords }
            .groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(5).map { it.key }

        return LocalContextBundle(
            messages = chronological,
            totalAvailable = cleanMessages.size,
            omittedCount = (cleanMessages.size - chronological.size).coerceAtLeast(0),
            topicHints = topicHints,
            characterCount = usedCharacters
        )
    }

    private fun terms(value: String): Set<String> =
        tokenPattern.findAll(value.lowercase(Locale.ROOT)).map { it.value }
            .filterNot { it in stopWords }.toSet()

    private fun sanitize(value: String): String =
        value.replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), " ")
            .replace(Regex("\\s+"), " ").trim()
}
