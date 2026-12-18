package app.socialos.intelligence

import org.junit.Assert.assertEquals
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
    fun acceptsExactlyAtRequiredMemoryBoundary() {
        val modelBytes = 256L * 1024L * 1024L
        val required = modelBytes * LocalModelMemoryPolicy.MODEL_OVERHEAD_NUMERATOR /
            LocalModelMemoryPolicy.MODEL_OVERHEAD_DENOMINATOR +
            LocalModelMemoryPolicy.SYSTEM_RESERVE_BYTES
        val atBoundary = LocalModelMemoryPolicy.evaluate(modelBytes, required, false)
        val belowBoundary = LocalModelMemoryPolicy.evaluate(modelBytes, required - 1L, false)

        assertTrue(atBoundary.accepted)
        assertFalse(belowBoundary.accepted)
    }

    @Test
    fun saturatesRequiredMemoryInsteadOfOverflowingForHugeModelSizes() {
        val result = LocalModelMemoryPolicy.evaluate(
            modelBytes = Long.MAX_VALUE,
            availableBytes = Long.MAX_VALUE,
            lowMemory = false
        )

        assertFalse(result.accepted)
        assertTrue(result.requiredBytes > 0L)
    }

    @Test
    fun rejectsNegativeAvailableMemoryAndNegativeReserve() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            LocalModelMemoryPolicy.evaluate(1L, -1L, false)
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            LocalModelMemoryPolicy.evaluate(1L, 1L, false, systemReserveBytes = -1L)
        }
    }

    @Test
    fun supportsRamScaledSystemReserveForLowerAndHigherMemoryDevices() {
        val modelBytes = 200L * 1024L * 1024L
        val fixedReserve = LocalModelMemoryPolicy.SYSTEM_RESERVE_BYTES
        val fourGbReserve = maxOf(fixedReserve, 4L * 1024L * 1024L * 1024L / 10L)
        val sixGbReserve = maxOf(fixedReserve, 6L * 1024L * 1024L * 1024L / 10L)

        val fourGb = LocalModelMemoryPolicy.evaluate(
            modelBytes, Long.MAX_VALUE, false, systemReserveBytes = fourGbReserve
        )
        val sixGb = LocalModelMemoryPolicy.evaluate(
            modelBytes, Long.MAX_VALUE, false, systemReserveBytes = sixGbReserve
        )

        assertTrue(fourGb.accepted)
        assertTrue(sixGb.accepted)
        assertTrue(sixGb.requiredBytes > fourGb.requiredBytes)
    }

    @Test
    fun ggufInferenceReserveDoesNotRequireAllocatingTheResidentModelAgain() {
        val boundary = GgufInferenceMemoryPolicy.evaluate(
            availableBytes = GgufInferenceMemoryPolicy.MINIMUM_FREE_BYTES,
            lowMemory = false,
            totalMemoryBytes = 4L * 1024L * 1024L * 1024L
        )
        val below = GgufInferenceMemoryPolicy.evaluate(
            availableBytes = GgufInferenceMemoryPolicy.MINIMUM_FREE_BYTES - 1L,
            lowMemory = false,
            totalMemoryBytes = 4L * 1024L * 1024L * 1024L
        )

        assertTrue(boundary.accepted)
        assertFalse(below.accepted)
        assertEquals(GgufInferenceMemoryPolicy.MINIMUM_FREE_BYTES, boundary.requiredBytes)
    }

    @Test
    fun ggufInferenceReserveScalesForHigherRamAndRejectsLowMemoryState() {
        val higherRam = GgufInferenceMemoryPolicy.evaluate(
            availableBytes = Long.MAX_VALUE,
            lowMemory = false,
            totalMemoryBytes = 12L * 1024L * 1024L * 1024L
        )
        val lowMemory = GgufInferenceMemoryPolicy.evaluate(
            availableBytes = Long.MAX_VALUE,
            lowMemory = true,
            totalMemoryBytes = 4L * 1024L * 1024L * 1024L
        )

        assertTrue(higherRam.accepted)
        assertTrue(higherRam.requiredBytes > GgufInferenceMemoryPolicy.MINIMUM_FREE_BYTES)
        assertFalse(lowMemory.accepted)
    }

    @Test
    fun ggufInferenceReserveRejectsNegativeMemoryInputs() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            GgufInferenceMemoryPolicy.evaluate(-1L, false, 4L)
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            GgufInferenceMemoryPolicy.evaluate(1L, false, -1L)
        }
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
