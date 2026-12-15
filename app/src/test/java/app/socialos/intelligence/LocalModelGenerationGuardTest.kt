package app.socialos.intelligence

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalModelGenerationGuardTest {
    @Test
    fun rejectsASecondRequestUntilTheFirstFinishes() {
        val guard = LocalModelGenerationGuard()

        assertTrue(guard.tryStart())
        assertFalse(guard.tryStart())

        guard.finish()

        assertTrue(guard.tryStart())
    }

    @Test
    fun finishingAnIdleGuardDoesNotPreventFutureRequests() {
        val guard = LocalModelGenerationGuard()

        guard.finish()

        assertTrue(guard.tryStart())
        assertFalse(guard.tryStart())
    }
}
