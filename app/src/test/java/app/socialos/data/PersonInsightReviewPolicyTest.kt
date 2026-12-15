package app.socialos.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonInsightReviewPolicyTest {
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

    @Test fun pendingUpdateRequiresActiveInsightAndPendingProposal() {
        assertTrue(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", listOf(4L, 5L)))
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("dismissed", "pending", listOf(4L)))
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "kept", listOf(4L)))
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", emptyList()))
    }

    @Test fun pendingUpdateRejectsInvalidOrDuplicateEvidenceIds() {
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", listOf(0L, 4L)))
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", listOf(-2L)))
        assertFalse(PersonInsightReviewPolicy.canAcceptPendingUpdate("active", "pending", listOf(4L, 4L)))
    }
}
