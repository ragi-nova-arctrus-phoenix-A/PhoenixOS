package app.socialos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class InsightHistoryMessageBatchingTest {
    @Test fun largeHistoryEvidenceIdsAreSplitIntoSafeSqlBatches() {
        val ids = (1L..1000L).toList()
        val batches = chunkMessageIdsForLookup(ids)
        assertEquals(listOf(400, 400, 200), batches.map { it.size })
        assertEquals(ids, batches.flatten())
    }

    @Test fun duplicateMessageIdsAreRemovedBeforeBatching() {
        assertEquals(listOf(listOf(1L, 2L), listOf(3L)), chunkMessageIdsForLookup(listOf(1L, 2L, 1L, 3L), 2))
    }

    @Test fun emptyInputProducesNoQueries() {
        assertEquals(emptyList<List<Long>>(), chunkMessageIdsForLookup(emptyList()))
    }

    @Test fun evidencePreviewBatchingKeepsLargeIdsWithinSafeParameterLimit() {
        val batches = chunkMessageIdsForLookup((1L..2500L).toList())
        assertEquals(listOf(400, 400, 400, 400, 400, 400, 100), batches.map { it.size })
        assertEquals((1L..2500L).toList(), batches.flatten())
    }

    @Test fun invalidBatchSizesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { chunkMessageIdsForLookup(listOf(1L), 0) }
        assertThrows(IllegalArgumentException::class.java) { chunkMessageIdsForLookup(listOf(1L), 901) }
    }
}
