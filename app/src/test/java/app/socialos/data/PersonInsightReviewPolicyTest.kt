package app.socialos.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonInsightReviewPolicyTest {
    @Test fun historyRetentionLimitIsPositiveAndBounded() {
        assertEquals(50, MAX_PERSON_INSIGHT_HISTORY_PER_INSIGHT)
    }

    @Test fun dismissRequiresSupportedTargetStateAndNonBlankStatement() {
        assertTrue(PersonInsightReviewPolicy.canDismiss("dismissed", "Observed topic"))
        assertFalse(PersonInsightReviewPolicy.canDismiss("active", "Observed topic"))
        assertFalse(PersonInsightReviewPolicy.canDismiss("deleted", "Observed topic"))
        assertFalse(PersonInsightReviewPolicy.canDismiss("dismissed", "   "))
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

    @Test fun pendingUpdateRejectsMissingOrDeletedSourceMessages() {
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", "3,8", listOf(3L, 8L), 1))
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", "3,8", listOf(3L, 8L), 0))
        assertTrue(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", "3,8", listOf(3L, 8L), 2))
    }
}
