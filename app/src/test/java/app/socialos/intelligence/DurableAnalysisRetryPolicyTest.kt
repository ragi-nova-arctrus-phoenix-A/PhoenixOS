package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DurableAnalysisRetryPolicyTest {
    @Test
    fun firstFailureUsesTwoMinuteBackoff() {
        assertEquals(120_000L, DurableAnalysisRetryPolicy.delayMillis(1))
    }

    @Test
    fun delayDoublesUntilSixHourCap() {
        assertEquals(240_000L, DurableAnalysisRetryPolicy.delayMillis(2))
        assertEquals(7_680_000L, DurableAnalysisRetryPolicy.delayMillis(7))
        assertEquals(21_600_000L, DurableAnalysisRetryPolicy.delayMillis(8))
        assertEquals(21_600_000L, DurableAnalysisRetryPolicy.delayMillis(20))
    }

    @Test
    fun neverFailedWorkIsImmediatelyEligible() {
        assertTrue(DurableAnalysisRetryPolicy.isEligible(0, 0L, 1L))
    }

    @Test
    fun failedWorkWaitsForItsBackoffWindow() {
        val failedAt = 1_000_000L
        assertFalse(DurableAnalysisRetryPolicy.isEligible(1, failedAt, failedAt + 119_999L))
        assertTrue(DurableAnalysisRetryPolicy.isEligible(1, failedAt, failedAt + 120_000L))
    }

    @Test
    fun futureAttemptTimestampIsNotTreatedAsEligible() {
        assertFalse(DurableAnalysisRetryPolicy.isEligible(1, 2_000L, 1_999L))
    }
}
