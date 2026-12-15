package app.socialos.intelligence

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LatestOperationGuardTest {
    @Test
    fun newerOperationInvalidatesPreviousToken() {
        val guard = LatestOperationGuard()

        val first = guard.begin()
        val second = guard.begin()

        assertFalse(guard.isCurrent(first))
        assertTrue(guard.isCurrent(second))
    }

    @Test
    fun selectionChangeInvalidatesInFlightOperation() {
        val guard = LatestOperationGuard()

        val operation = guard.begin()
        guard.invalidate()

        assertFalse(guard.isCurrent(operation))
    }

    @Test
    fun invalidatingIdleGuardStillAllowsNextOperation() {
        val guard = LatestOperationGuard()
        guard.invalidate()

        val operation = guard.begin()

        assertTrue(guard.isCurrent(operation))
    }
}
