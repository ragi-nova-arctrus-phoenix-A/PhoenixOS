package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalInferenceMemoryPolicyTest {
    @Test
    fun acceptsExactlyAtThePostLoadReserveBoundary() {
        val required = LocalInferenceMemoryPolicy.MINIMUM_FREE_BYTES
        val atBoundary = LocalInferenceMemoryPolicy.evaluate(required, false, 4L * 1024L * 1024L * 1024L)
        val belowBoundary = LocalInferenceMemoryPolicy.evaluate(required - 1L, false, 4L * 1024L * 1024L * 1024L)

        assertTrue(atBoundary.accepted)
        assertFalse(belowBoundary.accepted)
        assertEquals(required, atBoundary.requiredBytes)
    }

    @Test
    fun scalesReserveWithDeviceRam() {
        val fourGb = LocalInferenceMemoryPolicy.evaluate(Long.MAX_VALUE, false, 4L * 1024L * 1024L * 1024L)
        val twelveGb = LocalInferenceMemoryPolicy.evaluate(Long.MAX_VALUE, false, 12L * 1024L * 1024L * 1024L)

        assertTrue(fourGb.accepted)
        assertTrue(twelveGb.accepted)
        assertTrue(twelveGb.requiredBytes > fourGb.requiredBytes)
    }

    @Test
    fun rejectsAndroidLowMemoryEvenWhenReportedFreeMemoryIsHigh() {
        val result = LocalInferenceMemoryPolicy.evaluate(Long.MAX_VALUE, true, 4L * 1024L * 1024L * 1024L)

        assertFalse(result.accepted)
        assertTrue(result.explanation.contains("low-memory"))
    }

    @Test
    fun rejectsInvalidMemoryInputs() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            LocalInferenceMemoryPolicy.evaluate(-1L, false, 4L)
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            LocalInferenceMemoryPolicy.evaluate(1L, false, -1L)
        }
    }
}
