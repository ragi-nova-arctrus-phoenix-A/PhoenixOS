package app.socialos.intelligence

import app.socialos.data.SocialMessage
import org.junit.Assert.assertEquals
import org.junit.Test

class ContextPreviewWindowTest {
    private fun message(id: Long, body: String = "Message $id", outgoing: Boolean = false, platform: String = "Test") = SocialMessage(
        id = id, platform = platform, sender = if (outgoing) "Self" else "Contact",
        body = body, receivedAt = id, conversationKey = "conversation", isOutgoing = outgoing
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

    @Test fun searchMatchesOlderMessagesAndSenderCaseInsensitively() {
        val messages = listOf(message(1, "Needle in an older message"), message(2, "Recent update"))
        assertEquals(listOf(1L), ContextPreviewWindow.filter(messages, "NEEDLE").map { it.id })
        assertEquals(listOf(1L, 2L), ContextPreviewWindow.filter(messages, "contact").map { it.id })
    }


    @Test fun searchMatchesImportedPlatformCaseInsensitively() {
        val messages = listOf(
            message(1, platform = "WhatsApp"),
            message(2, platform = "Instagram")
        )
        assertEquals(listOf(1L), ContextPreviewWindow.filter(messages, "WHATSAPP").map { it.id })
        assertEquals(listOf(2L), ContextPreviewWindow.filter(messages, "insta").map { it.id })
    }

    @Test fun directionFiltersSeparateIncomingAndOutgoingMessages() {
        val messages = listOf(message(1), message(2, outgoing = true), message(3))
        assertEquals(listOf(1L, 3L), ContextPreviewWindow.filter(messages, "", ContextMessageDirection.INCOMING).map { it.id })
        assertEquals(listOf(2L), ContextPreviewWindow.filter(messages, "", ContextMessageDirection.OUTGOING).map { it.id })
        assertEquals(listOf(1L, 2L, 3L), ContextPreviewWindow.filter(messages, "").map { it.id })
    }

    @Test fun combinesSearchAndDirectionFilters() {
        val messages = listOf(
            message(1, "Plan from contact"),
            message(2, "Plan sent by you", outgoing = true),
            message(3, "Different topic")
        )
        assertEquals(listOf(2L), ContextPreviewWindow.filter(messages, "plan", ContextMessageDirection.OUTGOING).map { it.id })
    }

    @Test fun outgoingSenderSearchUsesANamePrefixInsteadOfMatchingAnyContainedLetter() {
        val outgoing = listOf(message(1, "Thanks for checking", outgoing = true))
        assertEquals(emptyList<Long>(), ContextPreviewWindow.filter(outgoing, "o").map { it.id })
        assertEquals(listOf(1L), ContextPreviewWindow.filter(outgoing, "y").map { it.id })
        assertEquals(listOf(1L), ContextPreviewWindow.filter(outgoing, "you").map { it.id })
    }

    @Test fun emptySearchResultDoesNotReturnUnrelatedMessages() {
        assertEquals(emptyList<Long>(), ContextPreviewWindow.filter(listOf(message(1)), "absent").map { it.id })
    }
}
