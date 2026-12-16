package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WritingStyleSampleParserTest {
    @Test
    fun parsesNonEmptyLinesAsOutgoingMessagesWithoutArchiving() {
        val sample = WritingStyleSampleParser.parseLines(
            "  First message  \n\nSecond message\n   \nThird message  ",
            timestampBaseMillis = 1_000L
        )
        assertEquals(3, sample.size)
        assertEquals(listOf("First message", "Second message", "Third message"), sample.map { it.body })
        assertTrue(sample.all { it.isOutgoing })
        assertTrue(sample.all { it.platform == "Pasted text" })
        assertEquals(listOf(1_000L, 1_001L, 1_002L), sample.map { it.receivedAt })
    }

    @Test
    fun rejectsSamplesAboveTheBoundedMessageLimit() {
        val oversized = (0..WritingStyleSampleParser.MAX_SAMPLE_MESSAGES).joinToString("\n") { "Message $it" }
        val error = runCatching { WritingStyleSampleParser.parseLines(oversized) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun acceptsTheMaximumAllowedSampleSize() {
        val text = (0 until WritingStyleSampleParser.MAX_SAMPLE_MESSAGES).joinToString("\n") { "Message $it" }
        assertEquals(WritingStyleSampleParser.MAX_SAMPLE_MESSAGES, WritingStyleSampleParser.parseLines(text).size)
    }

    @Test
    fun parserPreservesScreenshotOcrSourceLabel() {
        val sample = WritingStyleSampleParser.parseLines(
            "First OCR line\nSecond OCR line",
            timestampBaseMillis = 5_000L,
            sourceLabel = "Screenshot OCR"
        )
        assertEquals(2, sample.size)
        assertTrue(sample.all { it.platform == "Screenshot OCR" })
    }

    @Test
    fun rejectsAnIndividualMessageAboveTheCharacterLimit() {
        val oversized = "x".repeat(WritingStyleSampleParser.MAX_MESSAGE_CHARACTERS + 1)
        val error = runCatching { WritingStyleSampleParser.parseLines(oversized) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun acceptsAnIndividualMessageAtTheCharacterLimit() {
        val message = "x".repeat(WritingStyleSampleParser.MAX_MESSAGE_CHARACTERS)
        val parsed = WritingStyleSampleParser.parseLines(message)
        assertEquals(message, parsed.single().body)
    }

    @Test
    fun rejectsBlankSourceLabels() {
        val error = runCatching {
            WritingStyleSampleParser.parseLines("sample", sourceLabel = "  ")
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun rejectsTimestampOverflowInsteadOfWrapping() {
        val error = runCatching {
            WritingStyleSampleParser.parseLines(
                "first\nsecond",
                timestampBaseMillis = Long.MAX_VALUE
            )
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun emptyTextProducesNoSampleMessages() {
        assertTrue(WritingStyleSampleParser.parseLines(" \n\n ").isEmpty())
    }
}
