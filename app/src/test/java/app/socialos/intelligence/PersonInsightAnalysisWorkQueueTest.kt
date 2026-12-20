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
    fun emptyModelPageAdvancesToNewestKnownMessageInsteadOfStalling() {
        assertEquals(20L, nextPersonModelInsightCursor(12L, emptyList(), 20L))
    }

    @Test
    fun modelAnalysisCursorNeverMovesBackwardsWhenHistoryShrinks() {
        assertEquals(20L, nextPersonModelInsightCursor(20L, listOf(18L, 19L), 19L))
    }

}
