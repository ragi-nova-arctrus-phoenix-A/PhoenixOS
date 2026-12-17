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
        assertEquals(1, result.linkedConversationCount)
        assertEquals(1, result.personActiveDayCount)
        assertEquals(1, result.userActiveDayCount)
        assertEquals(4, result.longestPersonMessageWords)
    }
    @Test fun pagedAccumulatorMatchesOneShotAnalysisAcrossCompleteHistory() {
        val messages = (1..1_275).map { index ->
            SocialMessage(
                id = index.toLong(),
                platform = "test",
                conversationKey = "c",
                sender = if (index % 3 == 0) "me" else "person",
                body = when (index % 5) {
                    0 -> "Are we still meeting? 🙂"
                    1 -> "A short reply"
                    2 -> "This is a slightly longer message with several words"
                    3 -> "Thanks!"
                    else -> "See you tomorrow"
                },
                receivedAt = (index / 4).toLong(),
                isOutgoing = index % 3 == 0
            )
        }.sortedWith(compareByDescending<SocialMessage> { it.receivedAt }.thenByDescending { it.id })

        val accumulator = CommunicationPatternAnalyzer.newAccumulator()
        messages.chunked(137).forEach(accumulator::addNewestFirst)

        assertEquals(CommunicationPatternAnalyzer.analyse(messages), accumulator.finish())
    }

    @Test fun pagedAccumulatorKeepsOnlyFiveNewestPersonExamples() {
        val messages = (1..40).map { index ->
            SocialMessage(
                id = index.toLong(),
                platform = "test",
                conversationKey = "c",
                sender = "person",
                body = "Message $index",
                receivedAt = index.toLong(),
                isOutgoing = false
            )
        }.sortedWith(compareByDescending<SocialMessage> { it.receivedAt }.thenByDescending { it.id })
        val accumulator = CommunicationPatternAnalyzer.newAccumulator()

        messages.chunked(7).forEach(accumulator::addNewestFirst)

        assertEquals(listOf(40L, 39L, 38L, 37L, 36L), accumulator.finish().sampleMessageIds)
    }

    @Test fun emptyThreadProducesZeroedMetrics() {
        val result = CommunicationPatternAnalyzer.analyse(emptyList())
        assertEquals(0, result.personMessageCount)
        assertEquals(0, result.averagePersonWords)
        assertEquals(0, result.personQuestionPercent)
        assertEquals(0, result.linkedConversationCount)
        assertEquals(0, result.personActiveDayCount)
        assertEquals(0, result.userActiveDayCount)
        assertEquals(0, result.longestPersonMessageWords)
    }
    @Test fun reportsDistinctChatsAndActivityDaysWithoutCountingDuplicateRows() {
        val messages = listOf(
            SocialMessage(id=1, platform="test", conversationKey="chat-a", sender="person", body="one two", receivedAt=1_000, isOutgoing=false),
            SocialMessage(id=2, platform="test", conversationKey="chat-b", sender="person", body="one two three four five", receivedAt=86_401_000, isOutgoing=false),
            SocialMessage(id=3, platform="test", conversationKey="chat-a", sender="me", body="reply", receivedAt=172_801_000, isOutgoing=true),
            SocialMessage(id=4, platform="test", conversationKey="chat-b", sender="me", body="reply", receivedAt=172_802_000, isOutgoing=true)
        )
        val result = CommunicationPatternAnalyzer.analyse(messages + messages.first())
        assertEquals(2, result.linkedConversationCount)
        assertEquals(2, result.personActiveDayCount)
        assertEquals(1, result.userActiveDayCount)
        assertEquals(5, result.longestPersonMessageWords)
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
