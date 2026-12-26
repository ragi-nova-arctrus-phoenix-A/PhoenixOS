package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonInsightAnalysisWorkQueueTest {
    @Test
    fun unchangedArchiveCursorDoesNotScheduleDuplicateAnalysis() {
        assertFalse(hasUnanalysedIncomingMessages(125L, 125L))
    }

    @Test
    fun newIncomingMessageSchedulesAnalysis() {
        assertTrue(hasUnanalysedIncomingMessages(125L, 126L))
    }

    @Test
    fun firstAnalysisIsScheduledForExistingHistory() {
        assertTrue(hasUnanalysedIncomingMessages(0L, 1L))
    }

    @Test
    fun emptyHistoryDoesNotScheduleAnalysis() {
        assertFalse(hasUnanalysedIncomingMessages(0L, 0L))
    }

    @Test
    fun deletedOrShrunkHistoryDoesNotMoveCursorBackwards() {
        assertFalse(hasUnanalysedIncomingMessages(126L, 125L))
    }
    @Test
    fun modelAnalysisCursorAdvancesByBoundedPagesAcrossTheWholeArchive() {
        val firstPage = nextPersonModelInsightCursor(0L, (1L..8L).toList(), 40L)
        assertEquals(8L, firstPage)
        assertTrue(hasUnanalysedIncomingMessages(firstPage, 40L))

        val secondPage = nextPersonModelInsightCursor(firstPage, (9L..16L).toList(), 40L)
        assertEquals(16L, secondPage)
        assertTrue(hasUnanalysedIncomingMessages(secondPage, 40L))
    }

    @Test
    fun modelPromptWindowAddsSixteenPrecedingMessagesAndKeepsNewPageChronological() {
        val precedingNewestFirst = (1L..16L).map { id ->
            app.socialos.data.SocialMessage(id, "Test", "Contact", "message-$id", id, "conversation", false)
        }.asReversed()
        val newPage = (17L..24L).map { id ->
            app.socialos.data.SocialMessage(id, "Test", "Contact", "message-$id", id, "conversation", false)
        }

        val promptMessages = personModelInsightPromptMessages(precedingNewestFirst, newPage)

        assertEquals((1L..24L).toList(), promptMessages.map { it.id })
        assertEquals(24, promptMessages.size)
    }

    @Test
    fun modelPromptWindowDeduplicatesOverlappingIdsWithoutChangingNewPageOrder() {
        val duplicate = app.socialos.data.SocialMessage(8L, "Test", "Contact", "newer-copy", 80L, "conversation", false)
        val preceding = listOf(
            app.socialos.data.SocialMessage(8L, "Test", "Contact", "old-copy", 8L, "conversation", false),
            app.socialos.data.SocialMessage(7L, "Test", "Contact", "message-7", 7L, "conversation", false)
        )
        val page = listOf(duplicate, app.socialos.data.SocialMessage(9L, "Test", "Contact", "message-9", 90L, "conversation", false))

        val promptMessages = personModelInsightPromptMessages(preceding, page)

        assertEquals(listOf(7L, 8L, 9L), promptMessages.map { it.id })
        assertEquals("newer-copy", promptMessages[1].body)
    }

    @Test
    fun emptyModelPageAdvancesToNewestKnownMessageInsteadOfStalling() {
        assertEquals(20L, nextPersonModelInsightCursor(12L, emptyList(), 20L))
    }

    @Test
    fun modelAnalysisCursorNeverMovesBackwardsWhenHistoryShrinks() {
        assertEquals(20L, nextPersonModelInsightCursor(20L, listOf(18L, 19L), 19L))
    }

}
