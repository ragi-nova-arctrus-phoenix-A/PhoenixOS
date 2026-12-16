package app.socialos.intelligence

import app.socialos.data.SocialMessage
import org.junit.Assert.assertEquals
import org.junit.Test

class ContextPreviewWindowTest {
    private fun message(id: Long) = SocialMessage(
        id = id, platform = "Test", sender = "Contact", body = "Message $id",
        receivedAt = id, conversationKey = "conversation"
    )

    @Test fun collapsedPreviewShowsLatestEightMessages() {
        val messages = (1L..12L).map(::message)
        assertEquals((5L..12L).toList(), ContextPreviewWindow.visible(messages, expanded = false).map { it.id })
    }

    @Test fun expandedPreviewShowsEveryPreparedMessageInOriginalOrder() {
        val messages = (1L..12L).map(::message)
        assertEquals(messages, ContextPreviewWindow.visible(messages, expanded = true))
    }

    @Test fun shortContextDoesNotHideAnyMessages() {
        val messages = (1L..3L).map(::message)
        assertEquals(messages, ContextPreviewWindow.visible(messages, expanded = false))
    }
}
