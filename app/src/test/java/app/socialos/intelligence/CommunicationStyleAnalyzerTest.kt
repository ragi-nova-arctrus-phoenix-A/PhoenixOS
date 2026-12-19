package app.socialos.intelligence

import app.socialos.data.SocialMessage
import org.junit.Assert.assertEquals
import org.junit.Test

class CommunicationStyleAnalyzerTest {
    private fun message(body: String, outgoing: Boolean = true, id: Long = 0L, receivedAt: Long = 1L) = SocialMessage(
        id = id,
        platform = "WhatsApp",
        sender = "Contact A",
        body = body,
        receivedAt = receivedAt,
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

    @Test fun plainLanguageSummaryDescribesOnlyMeasuredWritingSignals() {
        val profile = CommunicationStyleProfile(
            messageCount = 40,
            averageWords = 4,
            shortMessagePercent = 75,
            questionPercent = 40,
            exclamationPercent = 10,
            emojiMessagePercent = 50,
            lowercaseStartPercent = 25,
            greetingPercent = 5
        )

        assertEquals(
            "Across 40 approved messages, your writing usually keeps messages brief. question marks appear frequently, and emoji appear frequently.",
            CommunicationStyleAnalyzer.plainLanguageSummary(profile)
        )
    }

    @Test fun plainLanguageSummaryHandlesInsufficientSamples() {
        assertEquals(
            "There are not enough approved outgoing messages to describe your writing style yet.",
            CommunicationStyleAnalyzer.plainLanguageSummary(CommunicationStyleProfile(0, 0, 0, 0, 0, 0, 0, 0))
        )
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
    @Test fun newestPersistedOutgoingRowWinsWhenImportContainsDuplicateIds() {
        val profile = CommunicationStyleAnalyzer.analyze(
            listOf(
                message("lowercase stale copy", id = 7L, receivedAt = 100L),
                message("UPPERCASE latest copy", id = 7L, receivedAt = 200L),
                message("hello there", id = 8L, receivedAt = 300L),
                message("world today", id = 9L, receivedAt = 400L)
            )
        )

        assertEquals(3, profile.messageCount)
        assertEquals(67, profile.lowercaseStartPercent)
    }

}
