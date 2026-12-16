package app.socialos

import app.socialos.data.ContactMessagePreview
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileMessagePaginationTest {
    private fun preview(id: Long, body: String, receivedAt: Long = id, platform: String = "WhatsApp") = ContactMessagePreview(
        messageId = id,
        conversationKey = "conversation",
        platform = platform,
        conversationLabel = "Conversation",
        sender = "Sender",
        body = body,
        receivedAt = receivedAt,
        isOutgoing = false
    )

    @Test
    fun appendsOlderPageAfterExistingMessages() {
        val firstPage = listOf(preview(30, "newest"), preview(29, "older"))
        val nextPage = listOf(preview(28, "older still"), preview(27, "oldest"))
        assertEquals(
            listOf(30L, 29L, 28L, 27L),
            appendContactMessagePage(firstPage, nextPage).map { it.messageId }
        )
    }

    @Test
    fun duplicateMessageIdsAreNotAppendedTwice() {
        val firstPage = listOf(preview(30, "original"), preview(29, "older"))
        val nextPage = listOf(preview(29, "duplicate copy"), preview(28, "next"))
        val merged = appendContactMessagePage(firstPage, nextPage)
        assertEquals(listOf(30L, 29L, 28L), merged.map { it.messageId })
        assertEquals("older", merged[1].body)
    }

    @Test
    fun groupsTimelineByLocalDateWithoutChangingMessageOrder() {
        val sameDay = 1_700_000_000_000L
        val messages = listOf(
            preview(30, "newest same day", sameDay),
            preview(29, "older same day", sameDay),
            preview(20, "previous day", sameDay - 3L * 24L * 60L * 60L * 1000L)
        )
        val groups = groupContactMessagePreviewsByLocalDate(messages)
        assertEquals(2, groups.size)
        assertEquals(listOf(30L, 29L), groups[0].second.map { it.messageId })
        assertEquals(listOf(20L), groups[1].second.map { it.messageId })
    }

    @Test
    fun timelinePreviewsRetainTheirOriginalPlatformLabels() {
        val messages = listOf(
            preview(2, "Instagram message", platform = "Instagram"),
            preview(1, "WhatsApp message", platform = "WhatsApp")
        )

        assertEquals(listOf("Instagram", "WhatsApp"), messages.map { it.platform })
    }

    @Test
    fun emptyNextPageLeavesHistoryUnchanged() {
        val firstPage = listOf(preview(30, "newest"))
        assertEquals(firstPage, appendContactMessagePage(firstPage, emptyList()))
    }
}
