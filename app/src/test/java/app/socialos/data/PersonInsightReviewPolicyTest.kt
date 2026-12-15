package app.socialos.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonInsightReviewPolicyTest {
    @Test fun historyRetentionLimitIsPositiveAndBounded() {
        assertEquals(50, MAX_PERSON_INSIGHT_HISTORY_PER_INSIGHT)
    }

    @Test fun evidenceFrequencyLabelDoesNotPresentMachineFrequencyAsUserConfirmation() {
        assertEquals("User-confirmed wording", PersonInsightReviewPolicy.evidenceFrequencyLabel("user_confirmed", 0.82f))
        assertEquals("Observed in 82% of linked messages", PersonInsightReviewPolicy.evidenceFrequencyLabel("observed", 0.82f))
        assertEquals("Evidence frequency unavailable", PersonInsightReviewPolicy.evidenceFrequencyLabel("observed", Float.NaN))
        assertEquals("Observed in 100% of linked messages", PersonInsightReviewPolicy.evidenceFrequencyLabel("observed", 1.5f))
    }

    @Test fun dismissRequiresSupportedTargetStateAndNonBlankStatement() {
        assertTrue(PersonInsightReviewPolicy.canDismiss("dismissed", "Observed topic"))
        assertFalse(PersonInsightReviewPolicy.canDismiss("active", "Observed topic"))
        assertFalse(PersonInsightReviewPolicy.canDismiss("deleted", "Observed topic"))
        assertFalse(PersonInsightReviewPolicy.canDismiss("dismissed", "   "))
    }

    @Test fun correctionMustChangeTheCurrentStatement() {
        assertTrue(PersonInsightReviewPolicy.isMeaningfulCorrection("Original", "Revised"))
        assertTrue(PersonInsightReviewPolicy.isMeaningfulCorrection("Original", " Original with context "))
        assertFalse(PersonInsightReviewPolicy.isMeaningfulCorrection("Original", "Original"))
        assertFalse(PersonInsightReviewPolicy.isMeaningfulCorrection(" Original ", "Original"))
        assertFalse(PersonInsightReviewPolicy.isMeaningfulCorrection("Original", "   "))
    }

    @Test fun confirmationRejectsBlankCorrections() {
        assertTrue(PersonInsightReviewPolicy.canConfirm("Corrected wording"))
        assertFalse(PersonInsightReviewPolicy.canConfirm(""))
        assertFalse(PersonInsightReviewPolicy.canConfirm("  \n "))
    }

    @Test fun dismissingAnInsightAlsoClosesItsPendingProposal() {
        assertTrue(PersonInsightReviewPolicy.shouldDismissPendingProposal(true, "dismissed"))
        assertFalse(PersonInsightReviewPolicy.shouldDismissPendingProposal(false, "dismissed"))
        assertFalse(PersonInsightReviewPolicy.shouldDismissPendingProposal(true, "active"))
        assertTrue(PersonInsightReviewPolicy.shouldDismissPendingProposal(true, "corrected"))
        assertFalse(PersonInsightReviewPolicy.shouldDismissPendingProposal(false, "corrected"))
    }

    @Test fun pendingProposalRejectsBlankStatementsAndInvalidConfidence() {
        assertTrue(PersonInsightReviewPolicy.isValidPendingProposal("A valid observation", 0.75f))
        assertTrue(PersonInsightReviewPolicy.isValidPendingProposal("Boundary confidence", 0f))
        assertTrue(PersonInsightReviewPolicy.isValidPendingProposal("Boundary confidence", 1f))
        assertFalse(PersonInsightReviewPolicy.isValidPendingProposal("  ", 0.5f))
        assertFalse(PersonInsightReviewPolicy.isValidPendingProposal("Observation", Float.NaN))
        assertFalse(PersonInsightReviewPolicy.isValidPendingProposal("Observation", Float.POSITIVE_INFINITY))
        assertFalse(PersonInsightReviewPolicy.isValidPendingProposal("Observation", -0.01f))
        assertFalse(PersonInsightReviewPolicy.isValidPendingProposal("Observation", 1.01f))
    }

    @Test fun pendingUpdateRequiresActiveInsightAndPendingProposal() {
        assertTrue(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", "4,5", listOf(4L, 5L), 2))
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("dismissed", "pending", "4", listOf(4L), 1))
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "kept", "4", listOf(4L), 1))
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", "", emptyList(), 0))
    }

    @Test fun pendingUpdateRejectsInvalidOrDuplicateEvidenceIds() {
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", "0,4", listOf(0L, 4L), 2))
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", "-2", listOf(-2L), 1))
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", "4,4", listOf(4L, 4L), 2))
    }

    @Test fun pendingUpdateFingerprintMustMatchItsEvidenceIds() {
        assertTrue(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", "3,8,12", listOf(12L, 3L, 8L), 3))
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", "3,8", listOf(3L, 12L), 2))
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", "", listOf(3L), 1))
    }

    @Test fun historyEvidenceParsingRejectsMissingMalformedAndDuplicateIds() {
        assertEquals(listOf(2L, 9L), PersonInsightReviewPolicy.parseHistoryEvidenceIds("9,2"))
        assertEquals(null, PersonInsightReviewPolicy.parseHistoryEvidenceIds(""))
        assertEquals(null, PersonInsightReviewPolicy.parseHistoryEvidenceIds("2,nope"))
        assertEquals(null, PersonInsightReviewPolicy.parseHistoryEvidenceIds("0,2"))
        assertEquals(null, PersonInsightReviewPolicy.parseHistoryEvidenceIds("2,2"))
    }

    @Test fun historyEvidencePreviewsKeepEvidenceOrderAndOnlyAvailablePositiveIds() {
        assertEquals(
            listOf(9L, 2L),
            PersonInsightReviewPolicy.availableHistoryEvidenceIds(listOf(9L, 2L, 4L, 9L, 0L, -1L), setOf(2L, 9L, 11L))
        )
        assertEquals(emptyList<Long>(), PersonInsightReviewPolicy.availableHistoryEvidenceIds(listOf(2L, 3L), emptySet()))
    }

    @Test fun historyRestoreRequiresSameActiveInsightAndEveryOriginalMessage() {
        assertTrue(PersonInsightReviewPolicy.canRestoreHistory("i1", "active", "i1", "active", "Earlier wording", 0.75f, listOf(2L, 9L), listOf(9L, 2L)))
        assertFalse(PersonInsightReviewPolicy.canRestoreHistory("i1", "active", "i2", "active", "Earlier wording", 0.75f, listOf(2L), listOf(2L)))
        assertFalse(PersonInsightReviewPolicy.canRestoreHistory("i1", "dismissed", "i1", "active", "Earlier wording", 0.75f, listOf(2L), listOf(2L)))
        assertFalse(PersonInsightReviewPolicy.canRestoreHistory("i1", "active", "i1", "active", "Earlier wording", 0.75f, listOf(2L, 9L), listOf(2L)))
        assertFalse(PersonInsightReviewPolicy.canRestoreHistory("i1", "active", "i1", "active", "Earlier wording", 0.75f, emptyList(), emptyList()))
        assertFalse(PersonInsightReviewPolicy.canRestoreHistory("i1", "active", "i1", "dismissed", "Earlier wording", 0.75f, listOf(2L), listOf(2L)))
        assertFalse(PersonInsightReviewPolicy.canRestoreHistory("i1", "active", "i1", "active", " ", 0.75f, listOf(2L), listOf(2L)))
        assertFalse(PersonInsightReviewPolicy.canRestoreHistory("i1", "active", "i1", "active", "Earlier wording", Float.NaN, listOf(2L), listOf(2L)))
        assertFalse(PersonInsightReviewPolicy.canRestoreHistory("i1", "active", "i1", "active", "Earlier wording", 1.5f, listOf(2L), listOf(2L)))
    }

    @Test fun pendingUpdateRejectsMissingOrDeletedSourceMessages() {
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", "3,8", listOf(3L, 8L), 1))
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", "3,8", listOf(3L, 8L), 0))
        assertTrue(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", "3,8", listOf(3L, 8L), 2))
    }
}
