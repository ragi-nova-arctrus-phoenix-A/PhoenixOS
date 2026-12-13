package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenshotChatParserTest {
    @Test fun detectsLikelyChatAndSuggestsBubbleSides() {
        val result = ScreenshotChatParser.parse(
            listOf(
                ScreenshotOcrLine("Contact label", 420, 20, 650, 58),
                ScreenshotOcrLine("Are you coming?", 30, 180, 300, 225),
                ScreenshotOcrLine("Yes, on my way", 610, 260, 950, 305),
                ScreenshotOcrLine("Okay", 40, 340, 180, 385)
            ),
            imageWidth = 1_000,
            imageHeight = 1_600
        )
        assertTrue(result.isLikelyChat)
        assertEquals("Contact label", result.headerCandidate)
        assertEquals(2, result.incomingCount)
        assertEquals(1, result.outgoingCount)
        assertEquals(ScreenshotMessageSide.INCOMING, result.messages[0].side)
        assertEquals(ScreenshotMessageSide.OUTGOING, result.messages[1].side)
        assertTrue(result.warnings.any { it.contains("suggestions only") })
    }

    @Test fun keepsCenteredRowsUncertain() {
        val result = ScreenshotChatParser.parse(
            listOf(
                ScreenshotOcrLine("Chat name", 420, 10, 580, 50),
                ScreenshotOcrLine("A centered message", 350, 180, 650, 220),
                ScreenshotOcrLine("Another centered message", 340, 260, 660, 300),
                ScreenshotOcrLine("Third centered message", 360, 340, 640, 380)
            ),
            1_000,
            1_600
        )
        assertTrue(result.isLikelyChat)
        assertEquals(3, result.uncertainCount)
        assertEquals(ScreenshotMessageSide.UNCERTAIN, result.messages.first().side)
    }

    @Test fun rejectsOrdinaryImageTextWithTooFewRows() {
        val result = ScreenshotChatParser.parse(
            listOf(
                ScreenshotOcrLine("A poster title", 100, 100, 800, 180),
                ScreenshotOcrLine("Some event details", 100, 400, 800, 470)
            ),
            1_000,
            1_600
        )
        assertFalse(result.isLikelyChat)
        assertEquals(0.15f, result.confidence, 0.001f)
    }

    @Test fun oneToOneImportMapperLinksIncomingSideToConfirmedLabel() {
        val mapped = ScreenshotChatImportMapper.map(
            listOf(
                ScreenshotReviewedMessage("Hi", ScreenshotMessageSide.INCOMING),
                ScreenshotReviewedMessage("Hello", ScreenshotMessageSide.OUTGOING)
            ),
            "one_to_one",
            "Confirmed profile"
        )
        assertEquals("Confirmed profile", mapped[0].senderLabel)
        assertFalse(mapped[0].isOutgoing)
        assertEquals("You", mapped[1].senderLabel)
        assertTrue(mapped[1].isOutgoing)
    }

    @Test fun groupImportMapperNeverAttributesIncomingRowsToOnePerson() {
        val mapped = ScreenshotChatImportMapper.map(
            listOf(
                ScreenshotReviewedMessage("Hi", ScreenshotMessageSide.INCOMING),
                ScreenshotReviewedMessage("Hello", ScreenshotMessageSide.OUTGOING)
            ),
            "group",
            "Unassigned participant"
        )
        assertEquals("Unassigned participant", mapped[0].senderLabel)
        assertEquals("You", mapped[1].senderLabel)
    }

    @Test fun importMapperRejectsUncertainSides() {
        val error = runCatching {
            ScreenshotChatImportMapper.map(
                listOf(
                    ScreenshotReviewedMessage("Hi", ScreenshotMessageSide.UNCERTAIN),
                    ScreenshotReviewedMessage("Hello", ScreenshotMessageSide.OUTGOING)
                ),
                "one_to_one",
                "Person"
            )
        }.exceptionOrNull()
        assertNotNull(error)
    }

    @Test fun emptyOcrProducesUsefulWarning() {
        val result = ScreenshotChatParser.parse(emptyList(), 800, 1_200)
        assertFalse(result.isLikelyChat)
        assertNotNull(result.warnings.firstOrNull())
    }
}
