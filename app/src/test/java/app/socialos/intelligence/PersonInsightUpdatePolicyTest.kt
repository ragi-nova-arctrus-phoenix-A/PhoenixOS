package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonInsightUpdatePolicyTest {
    @Test fun unchangedEvidenceDoesNotCreateProposal() {
        assertFalse(PersonInsightUpdatePolicy.shouldCreateProposal(listOf(1, 2, 3), listOf(3, 2, 1), null))
    }

    @Test fun newEvidenceCreatesProposal() {
        assertTrue(PersonInsightUpdatePolicy.shouldCreateProposal(listOf(1, 2, 3), listOf(1, 2, 3, 4), null))
    }

    @Test fun keptProposalDoesNotResurfaceForSameEvidence() {
        val fingerprint = PersonInsightUpdatePolicy.fingerprint(listOf(4, 3, 2, 1))
        assertFalse(PersonInsightUpdatePolicy.shouldCreateProposal(listOf(1, 2, 3), listOf(1, 2, 3, 4), fingerprint))
    }

    @Test fun genuinelyNewEvidenceCanCreateAnotherProposal() {
        val previous = PersonInsightUpdatePolicy.fingerprint(listOf(1, 2, 3, 4))
        assertTrue(PersonInsightUpdatePolicy.shouldCreateProposal(listOf(1, 2, 3), listOf(1, 2, 3, 4, 5), previous))
    }

    @Test fun duplicateIdsDoNotChangeFingerprint() {
        assertEquals(PersonInsightUpdatePolicy.fingerprint(listOf(1, 2, 2, 3)), PersonInsightUpdatePolicy.fingerprint(listOf(3, 2, 1)))
    }
    @Test fun nonPositiveMessageIdsCannotCreateAnEvidenceFingerprint() {
        assertEquals("", PersonInsightUpdatePolicy.fingerprint(listOf(0L, -1L, -20L)))
        assertFalse(PersonInsightUpdatePolicy.shouldCreateProposal(listOf(1L, 2L), listOf(0L, -1L), null))
    }

    @Test fun invalidIdsAreIgnoredWhenValidEvidenceIsPresent() {
        assertEquals("1,2,3", PersonInsightUpdatePolicy.fingerprint(listOf(0L, 1L, -2L, 2L, 3L)))
        assertFalse(PersonInsightUpdatePolicy.shouldCreateProposal(listOf(1L, 2L), listOf(0L, 1L, 2L), null))
    }

}
