package app.socialos.intelligence

import app.socialos.data.SocialMessage
import kotlin.math.roundToInt

/**
 * Produces a compact, explainable communication-style profile from messages
 * already marked as outgoing during user-confirmed imports.
 *
 * It deliberately stores aggregate signals only; it does not upload or retain
 * message text and does not infer personality or relationship quality.
 */
data class CommunicationStyleProfile(
    val messageCount: Int,
    val averageWords: Int,
    val shortMessagePercent: Int,
    val questionPercent: Int,
    val exclamationPercent: Int,
    val emojiMessagePercent: Int,
    val lowercaseStartPercent: Int,
    val greetingPercent: Int
)

object CommunicationStyleAnalyzer {
    private val wordPattern = Regex("\\S+")

    /** Describes aggregate writing signals without turning them into personality or identity claims. */
    fun plainLanguageSummary(profile: CommunicationStyleProfile): String {
        if (profile.messageCount <= 0) {
            return "There are not enough approved outgoing messages to describe your writing style yet."
        }
        val length = when {
            profile.averageWords <= 5 && profile.shortMessagePercent >= 60 -> "usually keeps messages brief"
            profile.averageWords >= 15 && profile.shortMessagePercent < 35 -> "often writes more detailed messages"
            else -> "uses a mix of brief and detailed messages"
        }
        val questions = when {
            profile.questionPercent >= 35 -> "question marks appear frequently"
            profile.questionPercent >= 15 -> "question marks appear sometimes"
            else -> "few messages contain question marks"
        }
        val emoji = when {
            profile.emojiMessagePercent >= 40 -> "emoji appear frequently"
            profile.emojiMessagePercent >= 15 -> "emoji appear sometimes"
            else -> "emoji are uncommon"
        }
        return "Across ${profile.messageCount} approved messages, your writing $length. ${questions.replaceFirstChar { it.uppercase() }}, and $emoji."
    }

    fun analyze(messages: List<SocialMessage>): CommunicationStyleProfile {
        // Prefer the newest persisted row for duplicate IDs, while preserving
        // distinct unsaved rows that still carry the default ID of zero.
        val seenPersistedIds = HashSet<Long>()
        val outgoing = messages.withIndex()
            .filter { it.value.isOutgoing && it.value.body.isNotBlank() }
            .sortedWith(
                compareByDescending<IndexedValue<SocialMessage>> { it.value.receivedAt }
                    .thenByDescending { it.index }
            )
            .filter { indexed ->
                indexed.value.id <= 0L || seenPersistedIds.add(indexed.value.id)
            }
            .map { it.value }
        if (outgoing.isEmpty()) {
            return CommunicationStyleProfile(0, 0, 0, 0, 0, 0, 0, 0)
        }

        val bodies = outgoing.map { it.body.trim() }
        val total = bodies.size
        fun percent(predicate: (String) -> Boolean): Int =
            ((bodies.count(predicate) * 100.0) / total).roundToInt()

        val wordCounts = bodies.map(::wordCount)
        val averageWords = (wordCounts.sum().toDouble() / total).roundToInt()
        return CommunicationStyleProfile(
            messageCount = total,
            averageWords = averageWords,
            shortMessagePercent = ((wordCounts.count { it <= 5 } * 100.0) / total).roundToInt(),
            questionPercent = percent(CommunicationTextSignals::containsQuestionMark),
            exclamationPercent = percent { it.contains('!') },
            emojiMessagePercent = percent(CommunicationTextSignals::containsEmoji),
            lowercaseStartPercent = percent { body ->
                body.firstOrNull { it.isLetter() }?.isLowerCase() == true
            },
            greetingPercent = percent { CommunicationTextSignals.isGreeting(it) }
        )
    }

    private fun wordCount(value: String): Int = wordPattern.findAll(value).count()

}
