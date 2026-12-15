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
        outgoing: Boolean = false
    ) = ContactMessagePreview(
        messageId = id,
        conversationKey = "conversation-$id",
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
            message(2, "Family group", "Mira", "See you soon")
        )
        assertEquals(listOf(1L), filterContactMessagePreviews(messages, "you").map { it.messageId })
    }

    @Test
    fun blankSearchReturnsAllLoadedMessages() {
        val messages = listOf(message(1, "Family", "Mira", "Hello"), message(2, "Work", "Aarav", "Hi"))
        assertEquals(messages, filterContactMessagePreviews(messages, "   "))
    }

    @Test
    fun unknownSearchReturnsNoMessages() {
        val messages = listOf(message(1, "Family", "Mira", "Hello"))
        assertEquals(emptyList<Long>(), filterContactMessagePreviews(messages, "not present").map { it.messageId })
    }
}
