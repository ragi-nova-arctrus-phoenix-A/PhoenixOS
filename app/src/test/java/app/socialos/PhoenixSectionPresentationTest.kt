package app.socialos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoenixSectionPresentationTest {
    @Test
    fun eachPrimarySectionHasDistinctProductPurpose() {
        assertEquals("Your people", phoenixSectionPresentation("People").title)
        assertEquals("Relationship map", phoenixSectionPresentation("Relationship Map").title)
        assertEquals("Conversation history", phoenixSectionPresentation("Conversations").title)
        assertEquals("Settings", phoenixSectionPresentation("Settings").title)
    }

    @Test
    fun communicationProfileExplainsThatStyleDifferenceIsNotProof() {
        val presentation = phoenixSectionPresentation("Communication Profile")
        assertEquals("WRITING IDENTITY", presentation.eyebrow)
        assertTrue(presentation.description.contains("not proof of authorship"))
    }
}
