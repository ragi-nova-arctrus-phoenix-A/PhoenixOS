package app.socialos.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RelationshipSuggestionPolicyTest {
    @Test fun normalizesPairIndependentOfDiscoveryOrder() {
        assertEquals("alex" to "sam", RelationshipSuggestionPolicy.normalizedPair("sam", "alex"))
        assertEquals("alex" to "sam", RelationshipSuggestionPolicy.normalizedPair("alex", "sam"))
    }

    @Test fun rejectsSelfLinksAndBlankIdentities() {
        assertNull(RelationshipSuggestionPolicy.normalizedPair("alex", "alex"))
        assertNull(RelationshipSuggestionPolicy.normalizedPair("", "sam"))
        assertNull(RelationshipSuggestionPolicy.normalizedPair("alex", " "))
    }

    @Test fun requiresTwoDistinctPositiveEvidenceMessagesAndPlainDetails() {
        assertTrue(RelationshipSuggestionPolicy.isValidCandidate("alex", "sam", "Work colleagues", "Both discussed the same project directly.", listOf(10L, 11L)))
        assertFalse(RelationshipSuggestionPolicy.isValidCandidate("alex", "sam", "Work colleagues", "Only one message.", listOf(10L)))
        assertFalse(RelationshipSuggestionPolicy.isValidCandidate("alex", "sam", "Work colleagues", "Duplicate evidence.", listOf(10L, 10L)))
        assertFalse(RelationshipSuggestionPolicy.isValidCandidate("alex", "sam", "Work colleagues", "Invalid id.", listOf(10L, -1L)))
        assertFalse(RelationshipSuggestionPolicy.isValidCandidate("alex", "sam", " ", "No label.", listOf(10L, 11L)))
        assertFalse(RelationshipSuggestionPolicy.isValidCandidate("alex", "sam", "Work colleagues", " ", listOf(10L, 11L)))
    }

    @Test fun rejectsSamePersonEvenWithStrongEvidence() {
        assertFalse(RelationshipSuggestionPolicy.isValidCandidate("alex", "alex", "Friends", "They appear together.", listOf(1L, 2L)))
    }
}
