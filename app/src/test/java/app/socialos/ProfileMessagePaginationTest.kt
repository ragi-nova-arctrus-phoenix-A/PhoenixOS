package app.socialos

import app.socialos.data.ContactMessagePreview
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileMessagePaginationTest {
    private fun preview(id: Long, body: String, receivedAt: Long = id) = ContactMessagePreview(
        messageId = id,
        conversationKey = "conversation",
        conversationLabel = "Conversation",
        sender = "Sender",
        body = body,
        receivedAt = receivedAt,
        isOutgoing = false
    )

    @Test
    fun staleProfilePaginationResultsAreRejectedAfterSwitchingProfiles() {
        assertEquals(true, isCurrentProfileMessagePageRequest(4, 4, "contact-a", "contact-a"))
        assertEquals(false, isCurrentProfileMessagePageRequest(5, 4, "contact-a", "contact-a"))
        assertEquals(false, isCurrentProfileMessagePageRequest(5, 4, "contact-b", "contact-a"))
        assertEquals(false, isCurrentProfileMessagePageRequest(5, 5, null, "contact-a"))
    }

    @Test
    fun lookaheadRowDeterminesWhetherAnotherPageExists() {
        val exactPage = (1L..20L).map { preview(it, "message") }
        val lookaheadPage = (1L..21L).map { preview(it, "message") }
        val exact = splitContactMessagePage(exactPage, 20)
        val withLookahead = splitContactMessagePage(lookaheadPage, 20)
        assertEquals(20, exact.messages.size)
        assertEquals(false, exact.hasMore)
        assertEquals(20, withLookahead.messages.size)
        assertEquals(true, withLookahead.hasMore)
    }

    @Test
    fun shortPageDoesNotAdvertiseMoreHistory() {
        val page = splitContactMessagePage(listOf(preview(1, "only row")), 20)
        assertEquals(listOf(1L), page.messages.map { it.messageId })
        assertEquals(false, page.hasMore)
    }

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
    fun emptyNextPageLeavesHistoryUnchanged() {
        val firstPage = listOf(preview(30, "newest"))
        assertEquals(firstPage, appendContactMessagePage(firstPage, emptyList()))
    }
}
