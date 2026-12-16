package app.socialos.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightHistoryMessagePreviewTest {
    @Test fun fullPreviewIsNotMarkedAsTruncated() {
        val preview = InsightHistoryMessagePreview(1L, "hello", 10L, 5, "Alice", "conversation-1", "Alice chat")
        assertFalse(preview.isTruncated)
        assertTrue(preview.displayBody == preview.body)
    }

    @Test fun previewShorterThanSourceIsMarkedAsTruncated() {
        val preview = InsightHistoryMessagePreview(1L, "x".repeat(500), 10L, 1200, "Alice", "conversation-1", "Alice chat")
        assertTrue(preview.isTruncated)
        assertTrue(preview.displayBody.endsWith("… (excerpt)"))
    }

    @Test fun emojiSurrogatePairsUseCodePointLength() {
        val preview = InsightHistoryMessagePreview(1L, "\uD83D\uDE00".repeat(500), 10L, 600, "Alice", "conversation-1", "Alice chat")
        assertTrue(preview.isTruncated)
    }

    @Test fun completeEmojiBodyIsNotMarkedAsTruncated() {
        val preview = InsightHistoryMessagePreview(1L, "\uD83D\uDE00".repeat(500), 10L, 500, "Alice", "conversation-1", "Alice chat")
        assertFalse(preview.isTruncated)
    }

    @Test fun emptySourceDoesNotClaimTruncation() {
        val preview = InsightHistoryMessagePreview(1L, "", 10L, 0, "Alice", "conversation-1", null)
        assertFalse(preview.isTruncated)
    }
}
