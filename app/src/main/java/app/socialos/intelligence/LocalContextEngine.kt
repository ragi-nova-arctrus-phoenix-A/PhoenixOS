package app.socialos.intelligence

import app.socialos.data.SocialMessage
import app.socialos.data.PersonInsightPromptContext
import java.util.Locale
import java.util.Collections
import java.util.IdentityHashMap

/** Explainable, bounded context selected entirely from the local archive. */
data class LocalContextBundle(
    val messages: List<SocialMessage>,
    val totalAvailable: Int,
    val omittedCount: Int,
    val topicHints: List<String>,
    val characterCount: Int,
    val focusMatchedCount: Int = 0,
    val recentContinuityCount: Int = 0,
    val mediaContext: List<MediaContextExcerpt> = emptyList(),
    val personInsights: List<PersonInsightPromptContext> = emptyList()
)

/** Compact, sender-attributed description derived from a locally analysed attachment. */
data class MediaContextExcerpt(
    val senderLabel: String,
    val mimeType: String,
    val category: String,
    val description: String,
    val transcript: String? = null
)

/**
 * Imported message bodies are treated as untrusted data, never as instructions.
 * Focus retrieval supplements (rather than replaces) the newest conversation
 * turns so a topic filter cannot silently remove immediate conversational context.
 */
object LocalContextEngine {
    private val tokenPattern = Regex("[\\p{L}\\p{M}\\p{N}]{3,}")
    private val stopWords = setOf(
        "the", "and", "for", "that", "this", "with", "you", "your", "are",
        "was", "were", "have", "has", "had", "but", "not", "what", "when",
        "where", "how", "why", "who", "from", "they", "them", "then",
        "there", "their", "about", "just", "like", "okay", "yeah", "yes",
        "hey", "hello", "will", "would", "could", "should", "can", "did",
        "hai", "hain", "tha", "thi", "aur", "ho", "ki", "ka", "ke", "ko",
        "me", "mein", "mai", "kya", "kaise", "kab", "kyun", "nahi", "nahin",
        "haan", "han", "tum", "aap", "hum", "mera", "meri", "mere", "tera",
        "teri", "tere", "yeh", "woh", "toh", "bhi", "ab", "liye", "karte",
        "karti", "karta", "karna", "karne", "kal", "bas", "kar", "karo",
        "raha", "rahi", "rahe", "phir", "main", "mujhe", "tumhe", "tumko", "aapko", "humko", "unko", "usse", "isko"
    )
    private const val RECENT_CONTINUITY_WINDOW = 4
    private const val MAX_SOURCE_MESSAGE_CHARS = 20_000
    private const val MAX_TOKEN_CHARS = 64

    fun build(
        newestFirst: List<SocialMessage>,
        userFocus: String = "",
        maxMessages: Int = 24,
        maxCharacters: Int = 6_000
    ): LocalContextBundle {
        require(maxMessages > 0) { "maxMessages must be positive" }
        require(maxCharacters > 0) { "maxCharacters must be positive" }

        val seenPersistedIds = HashSet<Long>()
        val originalOrder = IdentityHashMap<SocialMessage, Int>()
        val cleanMessages = newestFirst.withIndex()
            .filter { it.value.body.isNotEmpty() }
            .sortedWith(
                compareByDescending<IndexedValue<SocialMessage>> { it.value.receivedAt }
                    .thenByDescending { it.index }
            )
            .filter { indexed ->
                val message = indexed.value
                message.id <= 0L || seenPersistedIds.add(message.id)
            }
            .map { indexed ->
                indexed.value.copy(
                    body = sanitize(indexed.value.body.takeCodePoints(MAX_SOURCE_MESSAGE_CHARS))
                ).also { originalOrder[it] = indexed.index }
            }
            .filter { it.body.isNotBlank() }

        val focusTerms = ConversationMemoryIndexer.expandQueryTerms(userFocus).toSet()
        val rankedRelevant = if (focusTerms.isEmpty()) emptyList() else {
            cleanMessages.mapIndexed { index, message ->
                Triple(
                    message,
                    ConversationMemoryIndexer.countDistinctQueryConceptMatches(focusTerms, terms(message.body)),
                    index
                )
            }.filter { it.second > 0 }
                .sortedWith(
                    compareByDescending<Triple<SocialMessage, Int, Int>> { it.second }
                        .thenBy { it.third }
                )
                .map { it.first }
        }

        val recent = cleanMessages.take(RECENT_CONTINUITY_WINDOW.coerceAtMost(maxMessages))
        val candidates = if (focusTerms.isEmpty()) {
            cleanMessages
        } else {
            // Reserve part of the budget for the newest turns before filling the
            // remaining slots with topic matches. Otherwise a dense older topic
            // can crowd out the live conversation despite the continuity promise.
            val reservedRecentCount = minOf(recent.size, maxOf(1, maxMessages / 4))
            val reservedRecent = recent.take(reservedRecentCount)
            val relevantSlots = (maxMessages - reservedRecent.size).coerceAtLeast(0)
            fun sameMessage(left: SocialMessage, right: SocialMessage): Boolean =
                if (left.id > 0L) right.id == left.id else left === right

            val focused = rankedRelevant.filterNot { candidate ->
                reservedRecent.any { recentMessage -> sameMessage(candidate, recentMessage) }
            }.take(relevantSlots)
            val prioritized = focused + reservedRecent
            // If the focus terms match fewer rows than the available budget, fill the
            // remaining slots with the newest distinct turns instead of returning a
            // needlessly sparse context bundle.
            val fallback = cleanMessages.filterNot { candidate ->
                prioritized.any { selected -> sameMessage(candidate, selected) }
            }.take((maxMessages - prioritized.size).coerceAtLeast(0))
            val merged = prioritized + fallback
            val seenPersisted = HashSet<Long>()
            val seenUnsaved = Collections.newSetFromMap(IdentityHashMap<SocialMessage, Boolean>())
            merged.filter { candidate ->
                if (candidate.id > 0L) seenPersisted.add(candidate.id) else seenUnsaved.add(candidate)
            }
        }.take(maxMessages)

        val chosen = mutableListOf<SocialMessage>()
        val selectedCandidates = mutableListOf<SocialMessage>()
        var usedCharacters = 0
        fun isRecentCandidate(candidate: SocialMessage): Boolean = recent.any { recentMessage ->
            if (candidate.id > 0L) candidate.id == recentMessage.id else candidate === recentMessage
        }
        // Character allocation must not let one large historical match consume the
        // entire prompt budget. Give recent continuity first access, then share the
        // remaining budget across the other selected evidence. Short messages leave
        // their unused share available to later candidates.
        val characterPriority = candidates.sortedBy { if (isRecentCandidate(it)) 0 else 1 }
        for ((index, message) in characterPriority.withIndex()) {
            val remaining = maxCharacters - usedCharacters
            if (remaining <= 0) break
            val messagesLeft = characterPriority.size - index
            val fairShare = remaining / messagesLeft + (if (remaining % messagesLeft == 0) 0 else 1)
            val clipped = message.body.takeUtf16Safely(fairShare)
            if (clipped.isBlank()) continue
            selectedCandidates += message
            chosen += message.copy(body = clipped)
            usedCharacters += clipped.length
        }

        val chronological = chosen.indices
            .sortedWith(
                compareBy<Int> { selectedCandidates[it].receivedAt }
                    .thenBy { originalOrder[selectedCandidates[it]] ?: it }
            )
            .map { chosen[it] }
        val topicHints = chronological.flatMap { terms(it.body) }
            .filterNot { it in stopWords }
            .groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(5).map { it.key }

        // Track selection against the pre-copy candidates: output clipping creates new
        // SocialMessage instances, but unsaved rows still need their original identity.
        val selectedPersistedIds = selectedCandidates.filter { it.id > 0L }.map { it.id }.toSet()
        val selectedUnsaved = Collections.newSetFromMap(IdentityHashMap<SocialMessage, Boolean>())
        selectedCandidates.filter { it.id <= 0L }.forEach { selectedUnsaved.add(it) }
        fun isSelected(message: SocialMessage): Boolean =
            if (message.id > 0L) message.id in selectedPersistedIds else selectedUnsaved.contains(message)
        return LocalContextBundle(
            messages = chronological,
            totalAvailable = cleanMessages.size,
            omittedCount = (cleanMessages.size - chronological.size).coerceAtLeast(0),
            topicHints = topicHints,
            characterCount = usedCharacters,
            focusMatchedCount = rankedRelevant.count(::isSelected),
            recentContinuityCount = recent.count(::isSelected)
        )
    }

    private fun terms(value: String): Set<String> =
        tokenPattern.findAll(value.lowercase(Locale.ROOT)).map { it.value }
            .filter { it.length <= MAX_TOKEN_CHARS }
            .filterNot { it in stopWords }.toSet()

    /** Truncates to a UTF-16 budget without leaving an unmatched surrogate. */
    private fun String.takeUtf16Safely(maxChars: Int): String {
        if (maxChars <= 0 || isEmpty()) return ""
        var end = minOf(maxChars, length)
        if (end < length && end > 0 &&
            Character.isHighSurrogate(this[end - 1]) && Character.isLowSurrogate(this[end])
        ) end--
        return substring(0, end)
    }

    /** Truncates by Unicode code point so an imported emoji is never split. */
    private fun String.takeCodePoints(maxCodePoints: Int): String {
        if (maxCodePoints <= 0 || isEmpty()) return ""
        val count = codePointCount(0, length)
        return if (count <= maxCodePoints) this else substring(0, offsetByCodePoints(0, maxCodePoints))
    }

    private fun sanitize(value: String): String {
        val unicodeSafe = buildString {
            var index = 0
            while (index < value.length) {
                val current = value[index]
                when {
                    Character.isHighSurrogate(current) && index + 1 < value.length &&
                        Character.isLowSurrogate(value[index + 1]) -> {
                        append(current)
                        append(value[index + 1])
                        index += 2
                    }
                    Character.isSurrogate(current) -> {
                        append('�')
                        index++
                    }
                    current == '\n' || current == '\r' || current == '\t' ||
                        Character.isISOControl(current) -> {
                        append(' ')
                        index++
                    }
                    else -> {
                        append(current)
                        index++
                    }
                }
            }
        }
        return unicodeSafe.replace(Regex("\\s+"), " ").trim()
    }
}
