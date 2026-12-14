package app.socialos.intelligence

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalModelMemoryPolicyTest {
    @Test
    fun acceptsModelWhenEstimatedRuntimeAndReserveFit() {
        val result = LocalModelMemoryPolicy.evaluate(
            modelBytes = 400L * 1024L * 1024L,
            availableBytes = 1024L * 1024L * 1024L,
            lowMemory = false
        )
        assertTrue(result.accepted)
        assertTrue(result.requiredBytes > 400L * 1024L * 1024L)
    }

    @Test
    fun rejectsWhenAndroidReportsLowMemoryEvenIfBytesAppearSufficient() {
        val result = LocalModelMemoryPolicy.evaluate(
            modelBytes = 100L * 1024L * 1024L,
            availableBytes = 2L * 1024L * 1024L * 1024L,
            lowMemory = true
        )
        assertFalse(result.accepted)
        assertTrue(result.explanation.contains("low-memory"))
    }

    @Test
    fun rejectsWhenEstimatedRuntimeWouldConsumeSystemHeadroom() {
        val result = LocalModelMemoryPolicy.evaluate(
            modelBytes = 500L * 1024L * 1024L,
            availableBytes = 900L * 1024L * 1024L,
            lowMemory = false
        )
        assertFalse(result.accepted)
        assertTrue(result.explanation.contains("smaller quantised model"))
    }

    @Test
    fun rejectsInvalidSizes() {
        try {
            LocalModelMemoryPolicy.evaluate(0L, 1024L, false)
            throw AssertionError("Expected invalid model size to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
