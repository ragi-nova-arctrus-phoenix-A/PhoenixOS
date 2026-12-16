package app.socialos.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class PersonInsightHistorySnapshotTest {
    private fun insight() = PersonInsight(
        insightId = "insight-a",
        contactId = "contact-a",
        category = "Recurring topic",
        statement = "Original observation",
        confidence = 0.75f,
        origin = "user_confirmed",
        status = "active",
        createdAt = 10L,
        updatedAt = 20L,
        lastObservedAt = 30L
    )

    @Test fun snapshotPreservesPriorCorrectionAndSortedEvidence() {
        val snapshot = PersonInsightHistorySnapshot.create(
            "history-a", insight(), listOf(9L, 3L, 5L), 40L
        )
        assertNotNull(snapshot)
        assertEquals("Original observation", snapshot?.statement)
        assertEquals("user_confirmed", snapshot?.origin)
        assertEquals("active", snapshot?.status)
        assertEquals(30L, snapshot?.lastObservedAt)
        assertEquals("3,5,9", snapshot?.evidenceMessageIds)
        assertEquals(40L, snapshot?.archivedAt)
    }

    @Test fun snapshotRejectsMissingHistoryIdentityOrInvalidEvidence() {
        assertNull(PersonInsightHistorySnapshot.create("", insight(), listOf(1L), 40L))
        assertNull(PersonInsightHistorySnapshot.create("history-a", insight(), listOf(0L, 1L), 40L))
        assertNull(PersonInsightHistorySnapshot.create("history-a", insight(), listOf(-1L), 40L))
    }

    @Test fun snapshotAllowsAnEmptyEvidenceSetWhenSourceRowsWereRemoved() {
        val snapshot = PersonInsightHistorySnapshot.create("history-a", insight(), emptyList(), 40L)
        assertNotNull(snapshot)
        assertEquals("", snapshot?.evidenceMessageIds)
    }
}
