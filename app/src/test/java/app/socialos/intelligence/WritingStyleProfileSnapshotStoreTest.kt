package app.socialos.intelligence

import app.socialos.data.SocialMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WritingStyleProfileSnapshotStoreTest {
    private fun message(id: Long, outgoing: Boolean = true) = SocialMessage(
        id = id,
        platform = "test",
        sender = if (outgoing) "You" else "Peer",
        body = "A sample message",
        receivedAt = id * 1000L,
        conversationKey = "conversation-$id",
        isOutgoing = outgoing
    )

    @Test
    fun fingerprintIsStableAcrossOrderingAndDuplicateRows() {
        val first = listOf(message(4), message(2), message(3))
        val reordered = listOf(message(3), message(2), message(2), message(4))
        assertEquals(
            WritingStyleProfileSnapshotStore.fingerprint(first),
            WritingStyleProfileSnapshotStore.fingerprint(reordered)
        )
    }

    @Test
    fun fingerprintIgnoresIncomingRowsAndUnsavedMessages() {
        val approved = listOf(message(1), message(2))
        val withNoise = approved + message(3, outgoing = false) + message(0)
        assertEquals(
            WritingStyleProfileSnapshotStore.fingerprint(approved),
            WritingStyleProfileSnapshotStore.fingerprint(withNoise)
        )
    }

    @Test
    fun snapshotRoundTripsOnlyAggregateProfileMetrics() {
        val messages = (1L..40L).map(::message)
        val profile = CommunicationStyleAnalyzer.analyze(messages)
        val snapshot = WritingStyleProfileSnapshotStore.create(profile, messages, 99L)
        assertEquals(profile, WritingStyleProfileSnapshotStore.toProfile(snapshot))
        assertEquals(99L, snapshot.updatedAt)
        assertTrue(snapshot.sourceFingerprint.isNotBlank())
    }

    @Test
    fun snapshotIsInvalidatedWhenApprovedSampleSetChanges() {
        val original = (1L..40L).map(::message)
        val snapshot = WritingStyleProfileSnapshotStore.create(
            CommunicationStyleAnalyzer.analyze(original), original, 99L
        )
        assertTrue(WritingStyleProfileSnapshotStore.isCurrent(snapshot, original))
        assertFalse(WritingStyleProfileSnapshotStore.isCurrent(snapshot, original.dropLast(1)))
    }
}
