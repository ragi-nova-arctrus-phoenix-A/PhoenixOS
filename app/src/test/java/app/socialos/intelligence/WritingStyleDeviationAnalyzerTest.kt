package app.socialos.intelligence

import app.socialos.data.SocialMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WritingStyleDeviationAnalyzerTest {
    private fun messages(count: Int, body: (Int) -> String) = (0 until count).map { i ->
        SocialMessage(platform="test",sender="user",body=body(i),receivedAt=i.toLong(),conversationKey="c",isOutgoing=true)
    }

    @Test fun requiresEnoughBaselineAndSampleMessages() {
        assertNull(WritingStyleDeviationAnalyzer.compare(messages(29){"hello there"}, messages(8){"hello"}))
        assertNull(WritingStyleDeviationAnalyzer.compare(messages(30){"hello there"}, messages(7){"hello"}))
    }

    @Test fun similarWritingStyleDoesNotFlagForReview() {
        val baseline = messages(40) { "hey there how are you?" }
        val sample = messages(10) { "hey there how are you?" }
        val result = WritingStyleDeviationAnalyzer.compare(baseline, sample)!!
        assertFalse(result.needsReview)
        assertEquals(0, result.differenceScore)
    }

    @Test fun stronglyDifferentBatchIsFlaggedAsReviewSignal() {
        val baseline = messages(40) { "hey 😊" }
        val sample = messages(10) { "GOOD AFTERNOON! I WOULD LIKE TO DISCUSS THE PROJECT DETAILS IN DEPTH." }
        val result = WritingStyleDeviationAnalyzer.compare(baseline, sample)!!
        assertTrue(result.needsReview)
        assertTrue(result.notableDifferences.isNotEmpty())
    }
}
