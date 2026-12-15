package app.socialos.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightHistoryMessagePreviewTest {
    @Test fun fullPreviewIsNotMarkedAsTruncated() {
        val preview = InsightHistoryMessagePreview(1L, "hello", 10L, 5)
        assertFalse(preview.isTruncated)
    }

    @Test fun previewShorterThanSourceIsMarkedAsTruncated() {
        val preview = InsightHistoryMessagePreview(1L, "x".repeat(500), 10L, 1200)
        assertTrue(preview.isTruncated)
    }

    @Test fun emojiSurrogatePairsUseCodePointLength() {
        val preview = InsightHistoryMessagePreview(1L, "\uD83D\uDE00".repeat(500), 10L, 600)
        assertTrue(preview.isTruncated)
    }

    @Test fun completeEmojiBodyIsNotMarkedAsTruncated() {
        val preview = InsightHistoryMessagePreview(1L, "\uD83D\uDE00".repeat(500), 10L, 500)
        assertFalse(preview.isTruncated)
    }

    @Test fun emptySourceDoesNotClaimTruncation() {
        val preview = InsightHistoryMessagePreview(1L, "", 10L, 0)
        assertFalse(preview.isTruncated)
    }
}
