package app.socialos.intelligence

import app.socialos.data.SocialMessage
import org.junit.Assert.assertEquals
import org.junit.Test

class CommunicationStyleAnalyzerTest {
    private fun message(body: String, outgoing: Boolean = true) = SocialMessage(
        platform = "WhatsApp",
        sender = "Contact A",
        body = body,
        receivedAt = 1L,
        conversationKey = "test",
        isOutgoing = outgoing
    )

    @Test fun emptyArchiveProducesEmptyProfile() {
        assertEquals(0, CommunicationStyleAnalyzer.analyze(emptyList()).messageCount)
    }

    @Test fun onlyUserOutgoingMessagesContribute() {
        val profile = CommunicationStyleAnalyzer.analyze(
            listOf(message("hey there!", true), message("incoming question?", false))
        )
        assertEquals(1, profile.messageCount)
        assertEquals(100, profile.exclamationPercent)
        assertEquals(0, profile.questionPercent)
    }

    @Test fun greetingDetectionIncludesHindiAndHinglish() {
        val profile = CommunicationStyleAnalyzer.analyze(
            listOf(
                message("नमस्ते, कैसे हो?"),
                message("Salaam!"),
                message("Kal milte hain."),
                message("Hey there.", outgoing = false)
            )
        )
        assertEquals(3, profile.messageCount)
        assertEquals(67, profile.greetingPercent)
    }

    @Test fun profileContainsExplainableAggregateSignals() {
        val profile = CommunicationStyleAnalyzer.analyze(
            listOf(message("hey 😊"), message("okay?"), message("this is a longer message"))
        )
        assertEquals(3, profile.messageCount)
        assertEquals(100, profile.lowercaseStartPercent)
        assertEquals(33, profile.greetingPercent)
        assertEquals(33, profile.questionPercent)
        assertEquals(33, profile.emojiMessagePercent)
    }
}
