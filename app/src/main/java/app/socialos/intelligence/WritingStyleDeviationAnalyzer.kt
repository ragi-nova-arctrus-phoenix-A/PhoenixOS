package app.socialos.intelligence

import app.socialos.data.SocialMessage
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class WritingStyleFeatureDifference(
    val feature: String,
    val baselineValue: String,
    val sampleValue: String,
    val differencePoints: Int,
    /** Relative percentage for numeric averages; percentage-point gap for frequency features. */
    val differenceKind: String = "relative"
)

data class WritingStyleDeviation(
    val baselineMessageCount: Int,
    val sampleMessageCount: Int,
    val differenceScore: Int,
    val notableDifferences: List<String>,
    val exampleMessages: List<String>,
    val needsReview: Boolean,
    val featureDifferences: List<WritingStyleFeatureDifference> = emptyList(),
    /** Describes evidence volume only; it is not a probability that another person wrote the sample. */
    val evidenceVolume: String = "Limited sample"
)

/** Compares outgoing samples with messages explicitly approved as the user's own writing. */
object WritingStyleDeviationAnalyzer {
    const val REVIEW_THRESHOLD = 30

    private val tokenPattern = Regex("[\\p{L}\\p{N}']+")
    private val abbreviationPattern = Regex(
        "\\b(?:idk|imo|imho|tbh|ngl|btw|brb|lol|lmao|omw|rn|pls|thx|ty|afaik|fyi)\\b",
        RegexOption.IGNORE_CASE
    )
    private val punctuationCharacters = setOf(',', '.', ';', ':', '!', '?', '…', '—', '-')

    private data class StyleProfile(
        val messageCount: Int,
        val averageWords: Double,
        val averageWordLength: Double,
        val uniqueWordPercent: Int,
        val shortMessagePercent: Int,
        val questionPercent: Int,
        val exclamationPercent: Int,
        val emojiMessagePercent: Int,
        val lowercaseStartPercent: Int,
        val greetingPercent: Int,
        val averageSentenceWords: Double,
        val multiSentencePercent: Int,
        val punctuationVarietyPercent: Int,
        val ellipsisPercent: Int,
        val abbreviationPercent: Int,
        val commaPercent: Int,
        val multilinePercent: Int
    )

    fun compareTrustedBaseline(
        availableMessages: List<SocialMessage>,
        trustedMessageIds: Set<Long>,
        sampleMessages: List<SocialMessage>
    ): WritingStyleDeviation? {
        if (trustedMessageIds.isEmpty()) return null
        // A defensive caller can supply the same persisted row more than once. Resolve
        // duplicate IDs to the newest timestamp; for equal timestamps, later input wins.
        // This mirrors archive retrieval's deterministic newest-row policy.
        val trusted = availableMessages.withIndex().asSequence()
            .filter { (_, message) ->
                message.id > 0L && message.id in trustedMessageIds &&
                    message.isOutgoing && message.body.isNotBlank()
            }
            .groupBy { it.value.id }
            .values
            .map { duplicates ->
                duplicates.maxWithOrNull(
                    compareBy<IndexedValue<SocialMessage>> { it.value.receivedAt }
                        .thenBy { it.index }
                )!!.value
            }
            .sortedBy { it.receivedAt }
        return compare(trusted, sampleMessages)
    }

    fun compare(
        baselineMessages: List<SocialMessage>,
        sampleMessages: List<SocialMessage>
    ): WritingStyleDeviation? {
        val normalizedBaseline = normalizePersistedMessages(baselineMessages)
        val normalizedSample = normalizePersistedMessages(sampleMessages)
        val baseline = analyze(normalizedBaseline.filter { it.isOutgoing })
        val sample = analyze(normalizedSample.filter { it.isOutgoing })
        if (baseline.messageCount < 30 || sample.messageCount < 8) return null

        val differences = listOf(
            difference("Average message length", baseline.averageWords, sample.averageWords, true, "words"),
            difference("Average word length", baseline.averageWordLength, sample.averageWordLength, true, "characters"),
            difference("Vocabulary variety", baseline.uniqueWordPercent.toDouble(), sample.uniqueWordPercent.toDouble(), false, "% unique words"),
            difference("Short-message frequency", baseline.shortMessagePercent.toDouble(), sample.shortMessagePercent.toDouble(), false, "% of messages"),
            difference("Question frequency", baseline.questionPercent.toDouble(), sample.questionPercent.toDouble(), false, "% of messages"),
            difference("Exclamation frequency", baseline.exclamationPercent.toDouble(), sample.exclamationPercent.toDouble(), false, "% of messages"),
            difference("Emoji frequency", baseline.emojiMessagePercent.toDouble(), sample.emojiMessagePercent.toDouble(), false, "% of messages"),
            difference("Lowercase starts", baseline.lowercaseStartPercent.toDouble(), sample.lowercaseStartPercent.toDouble(), false, "% of messages"),
            difference("Greeting frequency", baseline.greetingPercent.toDouble(), sample.greetingPercent.toDouble(), false, "% of messages"),
            difference("Average sentence length", baseline.averageSentenceWords, sample.averageSentenceWords, true, "words"),
            difference("Multi-sentence messages", baseline.multiSentencePercent.toDouble(), sample.multiSentencePercent.toDouble(), false, "% of messages"),
            difference("Punctuation variety", baseline.punctuationVarietyPercent.toDouble(), sample.punctuationVarietyPercent.toDouble(), false, "% of messages"),
            difference("Ellipsis usage", baseline.ellipsisPercent.toDouble(), sample.ellipsisPercent.toDouble(), false, "% of messages"),
            difference("Abbreviation usage", baseline.abbreviationPercent.toDouble(), sample.abbreviationPercent.toDouble(), false, "% of messages"),
            difference("Comma usage", baseline.commaPercent.toDouble(), sample.commaPercent.toDouble(), false, "% of messages"),
            difference("Multi-line messages", baseline.multilinePercent.toDouble(), sample.multilinePercent.toDouble(), false, "% of messages")
        ).sortedByDescending { it.differencePoints }

        val score = differences.map { it.differencePoints }.average().roundToInt().coerceIn(0, 100)
        val notable = differences.filter { it.differencePoints >= 25 }.map { it.feature }
        val evidenceVolume = when {
            baseline.messageCount >= 300 && sample.messageCount >= 60 -> "Broader sample"
            baseline.messageCount >= 100 && sample.messageCount >= 20 -> "Moderate sample"
            else -> "Limited sample"
        }

        return WritingStyleDeviation(
            baselineMessageCount = baseline.messageCount,
            sampleMessageCount = sample.messageCount,
            differenceScore = score,
            notableDifferences = notable,
            // Prefer five readable, distinct examples over repeated copies of the
            // same message; preserve sample order so the preview remains predictable.
            exampleMessages = normalizedSample.asSequence()
                .filter { it.isOutgoing && it.body.isNotBlank() }
                .map { it.body.trim() }
                .distinctBy { it.lowercase(Locale.ROOT) }
                .take(5)
                .map { truncateCodePoints(it, 240) }
                .toList(),
            needsReview = score >= REVIEW_THRESHOLD,
            featureDifferences = differences,
            evidenceVolume = evidenceVolume
        )
    }

    /**
     * Baseline and sample rows can be repeated by paged/archive callers. Keep the newest
     * row for each positive database ID (later input wins timestamp ties), while
     * retaining every unsaved row because ID 0 is not a stable identity.
     */
    private fun normalizePersistedMessages(messages: List<SocialMessage>): List<SocialMessage> {
        val indexed = messages.withIndex()
        // Ignore blank and incoming rows before resolving duplicate persisted IDs.
        // Otherwise an invalid duplicate could shadow a valid outgoing sample.
        val eligible = indexed.filter { it.value.isOutgoing && it.value.body.isNotBlank() }
        val unsaved = eligible.filter { it.value.id <= 0L }
        val persisted = eligible.asSequence()
            .filter { it.value.id > 0L }
            .groupBy { it.value.id }
            .values
            .map { duplicates ->
                duplicates.maxWithOrNull(
                    compareBy<IndexedValue<SocialMessage>> { it.value.receivedAt }
                        .thenBy { it.index }
                )!!
            }
        return (unsaved + persisted).sortedBy { it.index }.map { it.value }
    }

    private fun analyze(messages: List<SocialMessage>): StyleProfile {
        val bodies = messages.asSequence()
            .filter { it.isOutgoing && it.body.isNotBlank() }
            .map { it.body.trim() }
            .toList()
        if (bodies.isEmpty()) {
            return StyleProfile(0, 0.0, 0.0, 0, 0, 0, 0, 0, 0, 0, 0.0, 0, 0, 0, 0, 0, 0)
        }

        val wordsByMessage = bodies.map { body ->
            tokenPattern.findAll(body.lowercase(Locale.ROOT)).map { it.value }.toList()
        }
        val allWords = wordsByMessage.flatten()
        val sentencesByMessage = bodies.map { body ->
            body.split(Regex("[.!?]+"))
                .map { sentence -> tokenPattern.findAll(sentence).count() }
                .filter { it > 0 }
        }
        fun percent(predicate: (String) -> Boolean): Int =
            (bodies.count(predicate) * 100.0 / bodies.size).roundToInt()

        return StyleProfile(
            messageCount = bodies.size,
            averageWords = wordsByMessage.map { it.size }.average(),
            averageWordLength = allWords.map { it.length }.averageOrZero(),
            uniqueWordPercent = wordsByMessage.map { words ->
                if (words.isEmpty()) 0.0 else words.distinct().size * 100.0 / words.size
            }.average().roundToInt(),
            shortMessagePercent = percent { tokenPattern.findAll(it).count() <= 5 },
            questionPercent = percent { it.contains('?') },
            exclamationPercent = percent { it.contains('!') },
            emojiMessagePercent = percent(::containsEmoji),
            lowercaseStartPercent = percent { body ->
                body.firstOrNull { it.isLetter() }?.isLowerCase() == true
            },
            greetingPercent = percent { CommunicationTextSignals.isGreeting(it) },
            averageSentenceWords = sentencesByMessage.flatten().averageOrZero(),
            multiSentencePercent = percent { body ->
                body.split(Regex("[.!?]+")).count { tokenPattern.containsMatchIn(it) } > 1
            },
            punctuationVarietyPercent = percent { body ->
                body.filter { it in punctuationCharacters }.toSet().size >= 2
            },
            ellipsisPercent = percent { it.contains("...") || it.contains('…') },
            abbreviationPercent = percent { abbreviationPattern.containsMatchIn(it) },
            commaPercent = percent { it.contains(',') },
            multilinePercent = percent { it.contains('\n') }
        )
    }

    private fun difference(
        name: String,
        baseline: Double,
        sample: Double,
        relative: Boolean,
        unit: String
    ): WritingStyleFeatureDifference {
        val delta = if (relative) relativeDifference(baseline, sample) else abs(baseline - sample).roundToInt()
        return WritingStyleFeatureDifference(
            feature = name,
            baselineValue = formatValue(baseline, unit),
            sampleValue = formatValue(sample, unit),
            differencePoints = delta.coerceIn(0, 100),
            differenceKind = if (relative) "relative" else "percentage points"
        )
    }

    private fun formatValue(value: Double, unit: String): String {
        val rounded = (value * 10.0).roundToInt() / 10.0
        return rounded.toString() + " " + unit
    }

    private fun relativeDifference(a: Double, b: Double): Int {
        val denominator = maxOf(1.0, a, b)
        return (abs(a - b) * 100.0 / denominator).roundToInt()
    }

    /** Truncates by Unicode code point so a preview never ends inside a surrogate pair. */
    private fun truncateCodePoints(value: String, maxCodePoints: Int): String {
        if (maxCodePoints <= 0) return ""
        val count = value.codePointCount(0, value.length)
        if (count <= maxCodePoints) return value
        val end = value.offsetByCodePoints(0, maxCodePoints)
        return value.substring(0, end)
    }

    private fun List<Int>.averageOrZero(): Double = if (isEmpty()) 0.0 else average()

    private fun containsEmoji(value: String): Boolean =
        value.codePoints().anyMatch { codePoint ->
            codePoint in 0x1F300..0x1FAFF ||
                codePoint in 0x2600..0x27BF ||
                codePoint in 0x1F1E6..0x1F1FF
        }
}
