package app.socialos.data

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageOccurrenceTrackerTest {
    @Test
    fun identicalMessagesReceiveSeparateStableOccurrenceSlots() {
        val tracker = MessageOccurrenceTracker()

        assertEquals(0, tracker.next("chat", 1000L, "Alex", "OK"))
        assertEquals(1, tracker.next("chat", 1000L, "Alex", "OK"))
        assertEquals(2, tracker.next("chat", 1000L, "Alex", "OK"))
    }

    @Test
    fun occurrenceSlotsAreScopedByConversationTimestampSenderAndBody() {
        val tracker = MessageOccurrenceTracker()

        assertEquals(0, tracker.next("chat-a", 1000L, "Alex", "OK"))
        assertEquals(0, tracker.next("chat-b", 1000L, "Alex", "OK"))
        assertEquals(0, tracker.next("chat-a", 1001L, "Alex", "OK"))
        assertEquals(0, tracker.next("chat-a", 1000L, "Sam", "OK"))
        assertEquals(0, tracker.next("chat-a", 1000L, "Alex", "No"))
        assertEquals(1, tracker.next("chat-a", 1000L, "Alex", "OK"))
    }

    @Test
    fun aNewTrackerReplaysTheSameOccurrenceSequenceForAnIncrementalReimport() {
        fun sequence() = MessageOccurrenceTracker().let { tracker ->
            listOf("OK", "OK", "Sure", "OK").map { body ->
                tracker.next("chat", 1000L, "Alex", body)
            }
        }

        assertEquals(sequence(), sequence())
        assertEquals(listOf(0, 1, 0, 2), sequence())
    }
}
