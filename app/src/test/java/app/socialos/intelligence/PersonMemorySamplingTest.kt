package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonMemorySamplingTest {
    @Test
    fun emptyHistoryHasNoSampleOffsets() {
        assertTrue(personMemorySampleIndices(0).isEmpty())
    }

    @Test
    fun smallHistoryIncludesEveryMessage() {
        assertEquals(listOf(0, 1, 2, 3), personMemorySampleIndices(4, 24))
    }

    @Test
    fun largeHistoryIsEvenlyDistributedAndIncludesBothEnds() {
        val offsets = personMemorySampleIndices(10_000, 24)

        assertEquals(24, offsets.size)
        assertEquals(0, offsets.first())
        assertEquals(9_999, offsets.last())
        assertTrue(offsets.zipWithNext().all { (left, right) -> right > left })
        assertTrue(offsets.zipWithNext().all { (left, right) -> right - left in 434..435 })
    }

    @Test
    fun oneSlotSelectsNewestMessage() {
        assertEquals(listOf(0), personMemorySampleIndices(500, 1))
    }

    @Test
    fun invalidSampleSizeIsRejected() {
        try {
            personMemorySampleIndices(10, 0)
            throw AssertionError("Expected sample size validation")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }
}
