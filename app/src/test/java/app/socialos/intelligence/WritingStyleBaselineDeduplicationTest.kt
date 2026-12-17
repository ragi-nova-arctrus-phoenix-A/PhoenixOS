package app.socialos.intelligence

import app.socialos.data.SocialMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class WritingStyleBaselineDeduplicationTest {
    private fun messages(count: Int, body: (Int) -> String): List<SocialMessage> =
        (0 until count).map { index ->
            SocialMessage(
                platform = "test",
                sender = "user",
                body = body(index),
                id = index + 1L,
                receivedAt = index.toLong(),
                conversationKey = "baseline",
                isOutgoing = true
            )
        }

    @Test
    fun compareDeduplicatesPersistedBaselineRowsUsingNewestTimestamp() {
        val baseline = messages(40) { "ordinary trusted baseline message" }
        val staleDuplicate = baseline.first().copy(
            body = "STALE COPY WITH A DIFFERENT STYLE!!!",
            receivedAt = -1L
        )
        val newestDuplicate = baseline.first().copy(
            body = "A newer baseline version with a different sentence structure.",
            receivedAt = 100L
        )
        val sample = messages(8) { "ordinary trusted baseline message" }
            .mapIndexed { index, message ->
                message.copy(id = index + 101L, receivedAt = index.toLong())
            }

        val actual = WritingStyleDeviationAnalyzer.compare(
            baseline + listOf(staleDuplicate, newestDuplicate),
            sample
        )
        val expectedBaseline = baseline.map { message ->
            if (message.id == baseline.first().id) newestDuplicate else message
        }
        val expected = WritingStyleDeviationAnalyzer.compare(expectedBaseline, sample)

        assertNotNull(actual)
        assertNotNull(expected)
        assertEquals(40, actual!!.baselineMessageCount)
        assertEquals(expected!!.differenceScore, actual.differenceScore)
        assertEquals(expected.featureDifferences, actual.featureDifferences)
    }

    @Test
    fun compareKeepsDistinctUnsavedBaselineRows() {
        val persisted = messages(30) { "trusted baseline message" }
        val unsaved = messages(2) { "additional unsaved baseline message" }
            .map { it.copy(id = 0L) }
        val sample = messages(8) { "trusted baseline message" }
        val result = WritingStyleDeviationAnalyzer.compare(persisted + unsaved, sample)

        assertNotNull(result)
        assertEquals(32, result!!.baselineMessageCount)
    }
}
