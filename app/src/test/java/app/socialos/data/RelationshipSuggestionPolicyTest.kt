package app.socialos.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RelationshipSuggestionPolicyTest {
    @Test fun mappingSnapshotRejectsIdentityCorrectionsDuringAnalysis() {
        val original = listOf(
            LinkedParticipant("chat-a", "A", "Chris", "person-a", "Alex", 1L),
            LinkedParticipant("chat-b", "B", "Sam", "person-b", "Sam", 1L)
        )
        val reordered = original.reversed().map { it.copy(contactName = "Renamed") }
        val corrected = original.map { if (it.conversationKey == "chat-a") it.copy(contactId = "person-c") else it }
        val expanded = original + LinkedParticipant("chat-c", "C", "Taylor", "person-c", "Taylor", 1L)
        assertTrue(RelationshipSuggestionPolicy.sameSenderMappings(original, reordered))
        assertFalse(RelationshipSuggestionPolicy.sameSenderMappings(original, corrected))
        assertFalse(RelationshipSuggestionPolicy.sameSenderMappings(original, expanded))
    }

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
        assertTrue(RelationshipSuggestionPolicy.isValidCandidate("alex", "sam", "Work colleagues", "Both discussed the same project directly.", listOf(10L, 11L), listOf("alex", "sam")))
        assertFalse(RelationshipSuggestionPolicy.isValidCandidate("alex", "sam", "Work colleagues", "Only one message.", listOf(10L), listOf("alex")))
        assertFalse(RelationshipSuggestionPolicy.isValidCandidate("alex", "sam", "Work colleagues", "Duplicate evidence.", listOf(10L, 10L), listOf("alex", "sam")))
        assertFalse(RelationshipSuggestionPolicy.isValidCandidate("alex", "sam", "Work colleagues", "Invalid id.", listOf(10L, -1L), listOf("alex", "sam")))
        assertFalse(RelationshipSuggestionPolicy.isValidCandidate("alex", "sam", " ", "No label.", listOf(10L, 11L), listOf("alex", "sam")))
        assertFalse(RelationshipSuggestionPolicy.isValidCandidate("alex", "sam", "Work colleagues", " ", listOf(10L, 11L), listOf("alex", "sam")))
    }

    @Test fun requiresEvidenceFromBothPeopleRatherThanCoPresence() {
        assertFalse(RelationshipSuggestionPolicy.isValidCandidate("alex", "sam", "Friends", "The group chat alone suggests this.", listOf(1L, 2L), listOf("alex", "alex")))
        assertFalse(RelationshipSuggestionPolicy.isValidCandidate("alex", "sam", "Friends", "A third person is the only author.", listOf(1L, 2L), listOf("alex", "taylor")))
    }

    @Test fun rejectsSamePersonEvenWithStrongEvidence() {
        assertFalse(RelationshipSuggestionPolicy.isValidCandidate("alex", "alex", "Friends", "They appear together.", listOf(1L, 2L), listOf("alex", "alex")))
    }
}
