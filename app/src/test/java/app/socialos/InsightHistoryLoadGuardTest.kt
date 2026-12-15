package app.socialos

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightHistoryLoadGuardTest {
    @Test fun currentRequestForOpenInsightCanApply() {
        assertTrue(isCurrentInsightHistoryRequest(4, 4, "person-a", "person-a"))
    }

    @Test fun olderGenerationCannotOverwriteNewerRequest() {
        assertFalse(isCurrentInsightHistoryRequest(5, 4, "person-a", "person-a"))
    }

    @Test fun closedOrDifferentInsightCannotReceiveLateResults() {
        assertFalse(isCurrentInsightHistoryRequest(4, 4, null, "person-a"))
        assertFalse(isCurrentInsightHistoryRequest(4, 4, "person-b", "person-a"))
    }
}
