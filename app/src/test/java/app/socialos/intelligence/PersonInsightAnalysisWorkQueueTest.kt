package app.socialos.intelligence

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
}
