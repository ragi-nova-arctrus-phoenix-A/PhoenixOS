package app.socialos

import app.socialos.data.ContactMessagePreview
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileMessageSearchTest {
    private fun message(
        id: Long,
        conversation: String,
        sender: String,
        body: String,
        outgoing: Boolean = false,
        platform: String = "WhatsApp"
    ) = ContactMessagePreview(
        messageId = id,
        conversationKey = "conversation-$id",
        platform = platform,
        conversationLabel = conversation,
        sender = sender,
        body = body,
        receivedAt = id,
        isOutgoing = outgoing
    )

    @Test
    fun searchMatchesConversationSenderAndBodyCaseInsensitively() {
        val messages = listOf(
            message(1, "Family group", "Mira", "Dinner at eight"),
            message(2, "Work", "Aarav", "Project update"),
            message(3, "Friends", "Mira", "Weekend plans")
        )
        assertEquals(listOf(1L, 3L), filterContactMessagePreviews(messages, " MIRA ").map { it.messageId })
        assertEquals(listOf(2L), filterContactMessagePreviews(messages, "PROJECT").map { it.messageId })
        assertEquals(listOf(1L), filterContactMessagePreviews(messages, "family").map { it.messageId })
    }

    @Test
    fun outgoingMessagesCanBeFoundByYouLabel() {
        val messages = listOf(
            message(1, "Family group", "Self", "On my way", outgoing = true),
            message(2, "Family group", "Mira", "Hello soon")
        )
        assertEquals(listOf(1L), filterContactMessagePreviews(messages, "you").map { it.messageId })
    }

    @Test
    fun directionFilterSeparatesIncomingAndOutgoingMessages() {
        val messages = listOf(
            message(1, "Family", "Mira", "Received hello"),
            message(2, "Family", "Self", "Sent reply", outgoing = true),
            message(3, "Work", "Aarav", "Another incoming")
        )
        assertEquals(
            listOf(1L, 3L),
            filterContactMessagePreviews(messages, "", ProfileMessageDirection.INCOMING).map { it.messageId }
        )
        assertEquals(
            listOf(2L),
            filterContactMessagePreviews(messages, "", ProfileMessageDirection.OUTGOING).map { it.messageId }
        )
        assertEquals(
            messages,
            filterContactMessagePreviews(messages, "", ProfileMessageDirection.ALL)
        )
    }

    @Test
    fun textSearchAndDirectionFilterAreCombined() {
        val messages = listOf(
            message(1, "Family", "Mira", "Plan details"),
            message(2, "Family", "Self", "Plan confirmed", outgoing = true),
            message(3, "Work", "Aarav", "Other topic")
        )
        assertEquals(
            listOf(2L),
            filterContactMessagePreviews(messages, "plan", ProfileMessageDirection.OUTGOING).map { it.messageId }
        )
    }

    @Test
    fun directionFilterExcludesTextMatchesFromTheOtherDirection() {
        val messages = listOf(
            message(1, "Family", "Mira", "Plan details"),
            message(2, "Family", "Self", "Plan confirmed", outgoing = true)
        )
        assertEquals(
            emptyList<Long>(),
            filterContactMessagePreviews(messages, "confirmed", ProfileMessageDirection.INCOMING).map { it.messageId }
        )
    }

    @Test
    fun blankSearchReturnsAllLoadedMessages() {
        val messages = listOf(message(1, "Family", "Mira", "Hello"), message(2, "Work", "Aarav", "Hi"))
        assertEquals(messages, filterContactMessagePreviews(messages, "   "))
    }

    @Test
    fun searchPageSplittingDetectsMoreResultsWithoutDroppingRows() {
        val rows = (1L..4L).map { message(it, "Chat", "Mira", "Message $it") }
        val (page, hasMore) = splitContactMessageSearchPage(rows, pageSize = 3)
        assertEquals(listOf(1L, 2L, 3L), page.map { it.messageId })
        assertEquals(true, hasMore)
        val (lastPage, lastHasMore) = splitContactMessageSearchPage(rows.takeLast(1), pageSize = 3)
        assertEquals(listOf(4L), lastPage.map { it.messageId })
        assertEquals(false, lastHasMore)
    }

    @Test
    fun sqlLikeSearchEscapesWildcardsAndBackslashesAsLiteralText() {
        assertEquals("100\\%\\_\\\\done", escapeSqlLikeQuery("100%_\\done"))
        assertEquals("", escapeSqlLikeQuery("   "))
    }

    @Test
    fun unknownSearchReturnsNoMessages() {
        val messages = listOf(message(1, "Family", "Mira", "Hello"))
        assertEquals(emptyList<Long>(), filterContactMessagePreviews(messages, "not present").map { it.messageId })
    }
}
