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

    @Test fun preservesDevanagariOcrTextWithoutRewritingIt() {
        val original = "नमस्ते, क्या आप कल मिल सकते हैं?"
        val result = ScreenshotChatParser.parse(
            listOf(
                ScreenshotOcrLine("चैट संपर्क", 420, 20, 650, 58),
                ScreenshotOcrLine(original, 30, 180, 300, 225),
                ScreenshotOcrLine("हाँ, बिल्कुल।", 610, 260, 950, 305),
                ScreenshotOcrLine("धन्यवाद", 40, 340, 180, 385)
            ),
            imageWidth = 1_000,
            imageHeight = 1_600
        )
        assertTrue(result.isLikelyChat)
        assertEquals(original, result.messages.first().text)
        assertEquals("हाँ, बिल्कुल।", result.messages[1].text)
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

    @Test fun stitchesMultiplePagesAndRemovesOnlyTwoRowExactOverlap() {
        val page1 = listOf(
            ScreenshotReviewedMessage("First message", ScreenshotMessageSide.INCOMING),
            ScreenshotReviewedMessage("Second message", ScreenshotMessageSide.OUTGOING),
            ScreenshotReviewedMessage("Third message", ScreenshotMessageSide.INCOMING)
        )
        val page2 = listOf(
            ScreenshotReviewedMessage("Second message", ScreenshotMessageSide.OUTGOING),
            ScreenshotReviewedMessage("Third message", ScreenshotMessageSide.INCOMING),
            ScreenshotReviewedMessage("Fourth message", ScreenshotMessageSide.OUTGOING)
        )
        val result = ScreenshotChatSequenceStitcher.stitch(listOf(page1, page2))
        assertEquals(4, result.messages.size)
        assertEquals(2, result.removedOverlapRows)
        assertEquals("Fourth message", result.messages.last().text)
    }

    @Test fun doesNotRemoveSingleRepeatedBoundaryMessage() {
        val repeated = ScreenshotReviewedMessage("OK", ScreenshotMessageSide.INCOMING)
        val result = ScreenshotChatSequenceStitcher.stitch(
            listOf(
                listOf(ScreenshotReviewedMessage("Earlier", ScreenshotMessageSide.OUTGOING), repeated),
                listOf(repeated, ScreenshotReviewedMessage("Later", ScreenshotMessageSide.OUTGOING))
            )
        )
        assertEquals(4, result.messages.size)
        assertEquals(0, result.removedOverlapRows)
        assertTrue(result.warnings.any { it.contains("one-row boundary match") })
    }

    @Test fun stitchRequiresUserSuppliedPageOrder() {
        val result = ScreenshotChatSequenceStitcher.stitch(
            listOf(
                listOf(ScreenshotReviewedMessage("A", ScreenshotMessageSide.INCOMING)),
                listOf(ScreenshotReviewedMessage("B", ScreenshotMessageSide.OUTGOING))
            )
        )
        assertEquals(listOf("A", "B"), result.messages.map { it.text })
        assertTrue(result.warnings.any { it.contains("order you selected") })
    }


    @Test fun sequenceEditorMovesRowsWithoutChangingTheirContent() {
        val rows = listOf(
            ScreenshotReviewedMessage("First", ScreenshotMessageSide.INCOMING),
            ScreenshotReviewedMessage("Second", ScreenshotMessageSide.OUTGOING),
            ScreenshotReviewedMessage("Third", ScreenshotMessageSide.INCOMING)
        )
        val moved = ScreenshotChatSequenceEditor.move(rows, 2, -1)
        assertEquals(listOf("First", "Third", "Second"), moved.map { it.text })
        assertEquals(ScreenshotMessageSide.INCOMING, moved[1].side)
        assertEquals(rows, ScreenshotChatSequenceEditor.move(rows, 0, -1))
        assertEquals(rows, ScreenshotChatSequenceEditor.move(rows, 2, 1))
    }

    @Test fun sequenceEditorRejectsNonAdjacentMoves() {
        val rows = listOf(ScreenshotReviewedMessage("Only", ScreenshotMessageSide.INCOMING))
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            ScreenshotChatSequenceEditor.move(rows, 0, 2)
        }
    }

    @Test fun sequenceEditorRemovesOnlyTheSelectedReviewedRow() {
        val rows = listOf(
            ScreenshotReviewedMessage("First", ScreenshotMessageSide.INCOMING),
            ScreenshotReviewedMessage("False OCR", ScreenshotMessageSide.UNCERTAIN),
            ScreenshotReviewedMessage("Last", ScreenshotMessageSide.OUTGOING)
        )
        val remaining = ScreenshotChatSequenceEditor.remove(rows, 1)
        assertEquals(listOf("First", "Last"), remaining.map { it.text })
        assertEquals(ScreenshotMessageSide.OUTGOING, remaining.last().side)
        assertEquals(rows, ScreenshotChatSequenceEditor.remove(rows, -1))
        assertEquals(rows, ScreenshotChatSequenceEditor.remove(rows, rows.size))
    }

    @Test fun screenshotPageOrderEditorMovesOnlyAdjacentPage() {
        val pages = listOf("first", "second", "third")
        assertEquals(listOf("second", "first", "third"), ScreenshotPageOrderEditor.move(pages, 1, -1))
        assertEquals(listOf("first", "third", "second"), ScreenshotPageOrderEditor.move(pages, 1, 1))
        assertEquals(pages, ScreenshotPageOrderEditor.move(pages, 0, -1))
        assertEquals(pages, ScreenshotPageOrderEditor.move(pages, 2, 1))
        assertEquals(pages, ScreenshotPageOrderEditor.move(pages, -1, 1))
    }

    @Test fun screenshotPageOrderEditorRejectsNonAdjacentMoves() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            ScreenshotPageOrderEditor.move(listOf("first", "second"), 0, 2)
        }
    }

    @Test fun keepsSideBySideBubblesAsSeparateRowsWhenTheirVerticalBoundsOverlap() {
        val result = ScreenshotChatParser.parse(
            listOf(
                ScreenshotOcrLine("Chat name", 420, 10, 580, 50),
                ScreenshotOcrLine("Incoming bubble", 30, 180, 300, 225),
                ScreenshotOcrLine("Outgoing bubble", 610, 195, 950, 240),
                ScreenshotOcrLine("Next incoming bubble", 40, 260, 260, 305)
            ),
            imageWidth = 1_000,
            imageHeight = 1_600
        )

        assertTrue(result.isLikelyChat)
        assertEquals(3, result.messages.size)
        assertEquals(ScreenshotMessageSide.INCOMING, result.messages[0].side)
        assertEquals(ScreenshotMessageSide.OUTGOING, result.messages[1].side)
        assertEquals(ScreenshotMessageSide.INCOMING, result.messages[2].side)
    }

    @Test fun stitchDoesNotTreatPunctuationDifferencesAsExactOverlap() {
        val result = ScreenshotChatSequenceStitcher.stitch(
            listOf(
                listOf(
                    ScreenshotReviewedMessage("Earlier", ScreenshotMessageSide.OUTGOING),
                    ScreenshotReviewedMessage("No!", ScreenshotMessageSide.INCOMING)
                ),
                listOf(
                    ScreenshotReviewedMessage("No?", ScreenshotMessageSide.INCOMING),
                    ScreenshotReviewedMessage("Next", ScreenshotMessageSide.OUTGOING)
                )
            )
        )

        assertEquals(4, result.messages.size)
        assertEquals(0, result.removedOverlapRows)
        assertEquals(listOf("Earlier", "No!", "No?", "Next"), result.messages.map { it.text })
    }

    @Test fun keepsWrappedLinesInOneBubbleWhenTheirHorizontalSpansOverlap() {
        val result = ScreenshotChatParser.parse(
            listOf(
                ScreenshotOcrLine("Chat name", 420, 10, 580, 50),
                ScreenshotOcrLine("A longer incoming message", 30, 180, 300, 210),
                ScreenshotOcrLine("continued here", 30, 212, 180, 242),
                ScreenshotOcrLine("Outgoing reply", 610, 280, 950, 310),
                ScreenshotOcrLine("Another incoming", 40, 350, 250, 380)
            ),
            imageWidth = 1_000,
            imageHeight = 1_600
        )

        assertTrue(result.isLikelyChat)
        assertEquals(3, result.messages.size)
        assertEquals("A longer incoming message continued here", result.messages[0].text)
        assertEquals(ScreenshotMessageSide.INCOMING, result.messages[0].side)
        assertEquals(ScreenshotMessageSide.OUTGOING, result.messages[1].side)
    }

}


    @Test fun stitchTreatsUnicodeCanonicalFormsAsTheSameReviewedText() {
        val composed = ScreenshotReviewedMessage("Café", ScreenshotMessageSide.INCOMING)
        val decomposed = ScreenshotReviewedMessage("Cafe\\u0301", ScreenshotMessageSide.INCOMING)
        val result = ScreenshotChatSequenceStitcher.stitch(
            listOf(
                listOf(
                    ScreenshotReviewedMessage("Earlier", ScreenshotMessageSide.OUTGOING),
                    composed,
                    ScreenshotReviewedMessage("Next", ScreenshotMessageSide.OUTGOING)
                ),
                listOf(
                    decomposed,
                    ScreenshotReviewedMessage("Next", ScreenshotMessageSide.OUTGOING),
                    ScreenshotReviewedMessage("Latest", ScreenshotMessageSide.INCOMING)
                )
            )
        )
        assertEquals(4, result.messages.size)
        assertEquals(2, result.removedOverlapRows)
        assertEquals("Latest", result.messages.last().text)
    }
