package app.socialos.intelligence

import app.socialos.data.SocialMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WritingStyleDeviationAnalyzerTest {
    private fun messages(count: Int, body: (Int) -> String) = (0 until count).map { i ->
        SocialMessage(
            platform = "test",
            sender = "user",
            body = body(i),
            id = i + 1L,
            receivedAt = i.toLong(),
            conversationKey = "c",
            isOutgoing = true
        )
    }

    @Test
    fun requiresEnoughBaselineAndSampleMessages() {
        assertNull(WritingStyleDeviationAnalyzer.compare(messages(29) { "hello there" }, messages(8) { "hello" }))
        assertNull(WritingStyleDeviationAnalyzer.compare(messages(30) { "hello there" }, messages(7) { "hello" }))
    }

    @Test
    fun similarWritingStyleDoesNotFlagForReview() {
        val baseline = messages(40) { "hey there how are you?" }
        val sample = messages(10) { "hey there how are you?" }
        val result = WritingStyleDeviationAnalyzer.compare(baseline, sample)!!
        assertFalse(result.needsReview)
        assertEquals(0, result.differenceScore)
    }

    @Test
    fun trustedBaselineUsesOnlyExplicitlyApprovedOutgoingMessageIds() {
        val trusted = messages(30) { "hey there how are you?" }.mapIndexed { index, message ->
            message.copy(id = index + 1L, receivedAt = index.toLong())
        }
        val unreviewedAndIncoming = messages(30) { "COMPLETELY DIFFERENT STYLE!!!" }.mapIndexed { index, message ->
            message.copy(id = index + 101L, isOutgoing = index % 2 == 0)
        }
        val sample = messages(8) { "hey there how are you?" }
        val result = WritingStyleDeviationAnalyzer.compareTrustedBaseline(
            availableMessages = trusted + unreviewedAndIncoming,
            trustedMessageIds = trusted.map { it.id }.toSet(),
            sampleMessages = sample
        )
        assertNotNull(result)
        assertEquals(0, result!!.differenceScore)
    }

    @Test
    fun emptyTrustedSelectionDoesNotFallBackToAllOutgoingMessages() {
        val archive = messages(40) { "ordinary outgoing message" }.mapIndexed { index, message ->
            message.copy(id = index + 1L)
        }
        assertNull(
            WritingStyleDeviationAnalyzer.compareTrustedBaseline(
                availableMessages = archive,
                trustedMessageIds = emptySet(),
                sampleMessages = messages(10) { "different sample" }
            )
        )
    }

    @Test
    fun trustedBaselineRejectsIncomingAndInvalidIds() {
        val candidates = messages(40) { "hello there" }.mapIndexed { index, message ->
            message.copy(id = if (index == 0) 0L else index.toLong(), isOutgoing = index != 1)
        }
        val ids = candidates.map { it.id }.toSet()
        val result = WritingStyleDeviationAnalyzer.compareTrustedBaseline(
            availableMessages = candidates,
            trustedMessageIds = ids,
            sampleMessages = messages(8) { "hello" }
        )
        assertNotNull(result)
        assertEquals(38, result!!.baselineMessageCount)
    }

    @Test
    fun stronglyDifferentBatchIsFlaggedAsReviewSignal() {
        val baseline = messages(40) { "hey 😊" }
        val sample = messages(10) { "GOOD AFTERNOON! I WOULD LIKE TO DISCUSS THE PROJECT DETAILS IN DEPTH." }
        val result = WritingStyleDeviationAnalyzer.compare(baseline, sample)!!
        assertTrue(result.needsReview)
        assertTrue(result.notableDifferences.isNotEmpty())
    }

    @Test
    fun exposesExplainableFeatureBreakdownAndSampleCoverage() {
        val baseline = messages(40) { "hey 😊 how are you?" }
        val sample = messages(10) { "GOOD AFTERNOON!!! IDK, I WOULD LIKE TO DISCUSS THIS IN DETAIL..." }
        val result = WritingStyleDeviationAnalyzer.compare(baseline, sample)!!
        assertTrue(result.featureDifferences.size >= 12)
        assertEquals("Broader sample", WritingStyleDeviationAnalyzer.compare(
            messages(300) { "hello there" },
            messages(60) { "hello there" }
        )!!.evidenceVolume)
        assertTrue(result.featureDifferences.any { it.feature == "Abbreviation usage" })
        assertTrue(result.featureDifferences.any { it.feature == "Punctuation variety" })
        assertTrue(result.featureDifferences.any { it.feature == "Vocabulary variety" })
        assertTrue(result.featureDifferences.all { it.differencePoints in 0..100 })
    }

    @Test
    fun punctuationAndSentenceStructureDifferencesAreMeasured() {
        val baseline = messages(40) { "hey, how are you? doing well." }
        val sample = messages(10) { "HEY!!!" }
        val result = WritingStyleDeviationAnalyzer.compare(baseline, sample)!!
        val features = result.featureDifferences.associateBy { it.feature }
        assertTrue(features.getValue("Punctuation variety").differencePoints > 0)
        assertTrue(features.getValue("Average sentence length").differencePoints > 0)
        assertTrue(features.getValue("Multi-sentence messages").differencePoints > 0)
    }

    @Test
    fun distinguishesRelativeDifferencesFromPercentagePointGaps() {
        val baseline = messages(40) { "hello there friend" }
        val sample = messages(10) { "HELLO!!!" }
        val result = WritingStyleDeviationAnalyzer.compare(baseline, sample)!!
        val features = result.featureDifferences.associateBy { it.feature }
        assertEquals("relative", features.getValue("Average message length").differenceKind)
        assertEquals("percentage points", features.getValue("Exclamation frequency").differenceKind)
    }

    @Test
    fun reviewThresholdIsExplicitAndConsistent() {
        assertEquals(30, WritingStyleDeviationAnalyzer.REVIEW_THRESHOLD)
        val baseline = messages(40) { "hey 😊" }
        val sample = messages(10) { "GOOD AFTERNOON! I WOULD LIKE TO DISCUSS THE PROJECT DETAILS IN DEPTH." }
        val result = WritingStyleDeviationAnalyzer.compare(baseline, sample)!!
        assertEquals(result.differenceScore >= WritingStyleDeviationAnalyzer.REVIEW_THRESHOLD, result.needsReview)
    }

    @Test
    fun comparisonCountsOnlyNonBlankOutgoingMessagesOnBothSides() {
        val baseline = messages(40) { "trusted baseline text" } + listOf(
            messages(1) { "" }.single(),
            messages(1) { "incoming baseline" }.single().copy(isOutgoing = false)
        )
        val sample = messages(12) { "sample text" }.toMutableList().apply {
            this[0] = this[0].copy(body = "")
            this[1] = this[1].copy(isOutgoing = false)
        }
        val result = WritingStyleDeviationAnalyzer.compare(baseline, sample)!!
        assertEquals(40, result.baselineMessageCount)
        assertEquals(10, result.sampleMessageCount)
    }

    @Test
    fun vocabularyVarietyDoesNotDependOnBatchSizeForRepeatedMessages() {
        val result = WritingStyleDeviationAnalyzer.compare(
            messages(30) { "hello there friend" },
            messages(8) { "hello there friend" }
        )!!
        val vocabulary = result.featureDifferences.single { it.feature == "Vocabulary variety" }
        assertEquals(0, vocabulary.differencePoints)
        assertEquals(0, result.differenceScore)
    }

    @Test
    fun greetingFrequencyRecognizesHindiAndHinglishAsWellAsEnglish() {
        val baseline = messages(40) { index ->
            if (index % 2 == 0) "नमस्ते, कैसे हो?" else "Namaste, kaise ho?"
        }
        val sample = messages(8) { index ->
            if (index % 2 == 0) "नमस्ते, कैसे हो?" else "Namaste, kaise ho?"
        }
        val result = WritingStyleDeviationAnalyzer.compare(baseline, sample)!!
        val greeting = result.featureDifferences.single { it.feature == "Greeting frequency" }
        assertEquals("100.0 % of messages", greeting.baselineValue)
        assertEquals("100.0 % of messages", greeting.sampleValue)
        assertEquals(0, greeting.differencePoints)
    }

    @Test
    fun resultNeverLabelsDifferenceAsAuthorProbability() {
        val result = WritingStyleDeviationAnalyzer.compare(
            messages(40) { "hey there" },
            messages(10) { "different text" }
        )!!
        assertFalse(result.evidenceVolume.contains("%"))
        assertFalse(result.evidenceVolume.contains("probability"))
    }
    @Test
    fun detectsMultilineMessageFrequencyDifferences() {
        val baseline = messages(40) { "first line\nsecond line" }
        val sample = messages(10) { "single line message" }
        val result = WritingStyleDeviationAnalyzer.compare(baseline, sample)!!
        val multiline = result.featureDifferences.single { it.feature == "Multi-line messages" }
        assertEquals("100.0 % of messages", multiline.baselineValue)
        assertEquals("0.0 % of messages", multiline.sampleValue)
        assertEquals(100, multiline.differencePoints)
    }

    @Test
    fun baselineDeduplicatesPersistedRowsUsingNewestTimestampAndLaterTieBreak() {
        val baseline = messages(40) { "ordinary trusted baseline message" }.mapIndexed { index, message ->
            message.copy(id = index + 1L, receivedAt = index.toLong())
        }
        val staleDuplicate = baseline.first().copy(body = "STALE DIFFERENT STYLE!!!", receivedAt = -1L)
        val newestDuplicate = baseline.first().copy(body = "ordinary trusted baseline message", receivedAt = 0L)
        val laterEqualTimestampDuplicate = baseline.first().copy(
            body = "ordinary trusted baseline message",
            receivedAt = 0L
        )
        val sample = messages(8) { "ordinary trusted baseline message" }
        val result = WritingStyleDeviationAnalyzer.compare(
            baseline + staleDuplicate + newestDuplicate + laterEqualTimestampDuplicate,
            sample
        )

        assertNotNull(result)
        assertEquals(40, result!!.baselineMessageCount)
        assertEquals(0, result.differenceScore)
    }

    @Test
    fun baselineKeepsDistinctUnsavedRowsWithoutStableIds() {
        val persisted = messages(30) { "ordinary trusted baseline message" }
        val unsaved = listOf(
            messages(1) { "ordinary trusted baseline message" }.single().copy(id = 0L),
            messages(1) { "ordinary trusted baseline message" }.single().copy(id = 0L)
        )
        val sample = messages(8) { "ordinary trusted baseline message" }
        val result = WritingStyleDeviationAnalyzer.compare(persisted + unsaved, sample)

        assertNotNull(result)
        assertEquals(32, result!!.baselineMessageCount)
    }

    @Test
    fun sampleDeduplicatesPersistedRowsUsingNewestTimestampAndLaterTieBreak() {
        val baseline = messages(40) { "ordinary trusted baseline message" }
        val sample = messages(8) { "ordinary trusted baseline message" }.mapIndexed { index, message ->
            message.copy(id = index + 100L, receivedAt = index.toLong())
        }
        val staleDuplicate = sample.first().copy(body = "STALE DIFFERENT STYLE!!!", receivedAt = -1L)
        val newestDuplicate = sample.first().copy(body = "ordinary trusted baseline message", receivedAt = 0L)
        val laterEqualTimestampDuplicate = sample.first().copy(
            body = "THIS IS THE LATER TIE WINNER!!!",
            receivedAt = 0L
        )
        val expectedSample = sample.toMutableList().apply {
            this[0] = laterEqualTimestampDuplicate
        }
        val result = WritingStyleDeviationAnalyzer.compare(
            baseline,
            sample + listOf(staleDuplicate, newestDuplicate, laterEqualTimestampDuplicate)
        )!!
        val expected = WritingStyleDeviationAnalyzer.compare(baseline, expectedSample)!!
        assertEquals(8, result.sampleMessageCount)
        assertEquals(expected.differenceScore, result.differenceScore)
    }

    @Test
    fun examplesAreDistinctAndIgnoreWhitespaceOnlyDuplicates() {
        val baseline = messages(40) { "trusted baseline message" }
        val sample = listOf(
            messages(1) { "  First sample message  " }.single().copy(id = 101L),
            messages(1) { "first sample message" }.single().copy(id = 102L),
            messages(1) { "Second sample message" }.single().copy(id = 103L),
            messages(1) { "   " }.single().copy(id = 104L),
            messages(1) { "Third sample message" }.single().copy(id = 105L),
            messages(1) { "Fourth sample message" }.single().copy(id = 106L),
            messages(1) { "Fifth sample message" }.single().copy(id = 107L),
            messages(1) { "Sixth sample message" }.single().copy(id = 108L),
            messages(1) { "Seventh sample message" }.single().copy(id = 109L)
        )
        val result = WritingStyleDeviationAnalyzer.compare(baseline, sample)!!
        assertEquals(5, result.exampleMessages.size)
        assertEquals(
            result.exampleMessages.size,
            result.exampleMessages.map { it.lowercase() }.distinct().size
        )
        assertTrue(result.exampleMessages.none { it.isBlank() })
    }

    @Test
    fun sampleRetainsEveryUnsavedMessageWithNonPositiveId() {
        val baseline = messages(40) { "ordinary trusted baseline message" }
        val unsaved = messages(8) { "ordinary trusted baseline message" }
            .map { it.copy(id = 0L) }
        val result = WritingStyleDeviationAnalyzer.compare(baseline, unsaved)!!
        assertEquals(8, result.sampleMessageCount)
    }

    @Test
    fun trustedBaselineKeepsNewestDuplicateIdAndUsesLaterInputForTimestampTies() {
        val original = messages(30) { "ordinary trusted baseline message" }.mapIndexed { index, message ->
            message.copy(id = index + 1L, receivedAt = index.toLong())
        }
        val staleDuplicate = original.first().copy(body = "STALE DUPLICATE STYLE!!!", receivedAt = -10L)
        val newestDuplicate = original.first().copy(body = "newer duplicate style", receivedAt = 0L)
        val laterEqualTimestampDuplicate = original.first().copy(
            body = "a deliberately different latest duplicate!!!",
            receivedAt = 0L
        )
        val sample = messages(8) { "ordinary trusted baseline message" }
        val result = WritingStyleDeviationAnalyzer.compareTrustedBaseline(
            availableMessages = listOf(staleDuplicate) + original + listOf(newestDuplicate, laterEqualTimestampDuplicate),
            trustedMessageIds = original.map { it.id }.toSet(),
            sampleMessages = sample
        )
        val expectedBaseline = original.map { message ->
            if (message.id == original.first().id) laterEqualTimestampDuplicate else message
        }
        val expected = WritingStyleDeviationAnalyzer.compare(expectedBaseline, sample)!!
        assertEquals(30, result!!.baselineMessageCount)
        assertEquals(expected.differenceScore, result.differenceScore)
    }

    @Test
    fun examplePreviewTruncationNeverSplitsUnicodeSurrogatePairs() {
        val baseline = messages(40) { "trusted baseline message" }
        val first = "a".repeat(239) + "😊" + " trailing text"
        val sample = listOf(first) + (1..7).map { "sample message $it" }
        val result = WritingStyleDeviationAnalyzer.compare(
            baseline,
            sample.mapIndexed { index, body ->
                messages(1) { body }.single().copy(id = 500L + index)
            }
        )!!
        val preview = result.exampleMessages.first()
        assertEquals(240, preview.codePointCount(0, preview.length))
        assertTrue(preview.endsWith("😊"))
        assertTrue(Character.isSurrogatePair(preview[preview.length - 2], preview.last()))
    }
}
