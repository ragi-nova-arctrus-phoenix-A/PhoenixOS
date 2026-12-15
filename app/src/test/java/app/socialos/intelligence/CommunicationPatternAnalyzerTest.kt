package app.socialos.intelligence

import app.socialos.data.SocialMessage
import org.junit.Assert.assertEquals
import org.junit.Test

class CommunicationPatternAnalyzerTest {
    @Test fun reportsDescriptiveCountsAndMessageStyleMetrics() {
        val messages = listOf(
            SocialMessage(id=1, platform="test", conversationKey="c", sender="person", body="Hey there 🙂", receivedAt=1, isOutgoing=false),
            SocialMessage(id=2, platform="test", conversationKey="c", sender="me", body="Hello!", receivedAt=2, isOutgoing=true),
            SocialMessage(id=3, platform="test", conversationKey="c", sender="person", body="Are you coming tomorrow?", receivedAt=3, isOutgoing=false),
            SocialMessage(id=4, platform="test", conversationKey="c", sender="me", body="Yes", receivedAt=4, isOutgoing=true)
        )
        val result = CommunicationPatternAnalyzer.analyse(messages)
        assertEquals(2, result.personMessageCount)
        assertEquals(2, result.userMessageCount)
        assertEquals(4, result.averagePersonWords)
        assertEquals(50, result.personQuestionPercent)
        assertEquals(50, result.personEmojiPercent)
        assertEquals(listOf(3L, 1L), result.sampleMessageIds)
    }
    @Test fun emptyThreadProducesZeroedMetrics() {
        val result = CommunicationPatternAnalyzer.analyse(emptyList())
        assertEquals(0, result.personMessageCount)
        assertEquals(0, result.averagePersonWords)
        assertEquals(0, result.personQuestionPercent)
    }
    @Test fun duplicateMessageIdsAreCountedOnce() {
        val message = SocialMessage(id=7, platform="test", conversationKey="c", sender="person", body="Hello", receivedAt=1, isOutgoing=false)
        assertEquals(1, CommunicationPatternAnalyzer.analyse(listOf(message, message)).personMessageCount)
    }
    @Test fun newestDuplicateArchiveRowDeterminesCommunicationMetrics() {
        val stale = SocialMessage(
            id = 7, platform = "test", conversationKey = "c", sender = "person",
            body = "Are you coming?", receivedAt = 1, isOutgoing = false
        )
        val latest = SocialMessage(
            id = 7, platform = "test", conversationKey = "c", sender = "person",
            body = "Hello there", receivedAt = 2, isOutgoing = false
        )
        val second = SocialMessage(
            id = 8, platform = "test", conversationKey = "c", sender = "person",
            body = "Good morning", receivedAt = 3, isOutgoing = false
        )

        val result = CommunicationPatternAnalyzer.analyse(listOf(stale, latest, second))

        assertEquals(2, result.personMessageCount)
        assertEquals(0, result.personQuestionPercent)
        assertEquals(listOf(8L, 7L), result.sampleMessageIds)
    }

}
