package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Test

class ReplyDraftCopyFormatterTest {
    @Test fun formatsAlternativesInStableOrderAndUsesEdits() {
        val drafts = listOf(
            ReplyDraft(ReplyStyle.NATURAL, "Original natural"),
            ReplyDraft(ReplyStyle.FRIENDLY, "Original friendly"),
            ReplyDraft(ReplyStyle.THOUGHTFUL, "Original thoughtful")
        )
        val formatted = ReplyDraftCopyFormatter.format(
            drafts,
            mapOf(ReplyStyle.FRIENDLY.name to "Edited friendly")
        )
        assertEquals(
            "NATURAL\nOriginal natural\n\nFRIENDLY\nEdited friendly\n\nTHOUGHTFUL\nOriginal thoughtful",
            formatted
        )
    }

    @Test fun preservesAnExplicitlyBlankEdit() {
        val drafts = listOf(ReplyDraft(ReplyStyle.NATURAL, "Original"))
        assertEquals("NATURAL\n", ReplyDraftCopyFormatter.format(drafts, mapOf(ReplyStyle.NATURAL.name to "")))
    }
}
