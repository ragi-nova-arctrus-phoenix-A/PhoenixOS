package app.socialos.connectors.meta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetaSelfIdentityPolicyTest {
    @Test fun preservesPreviouslyConfirmedSelfLabelWhenNoNewSelectionIsProvided() {
        assertEquals(
            setOf("Alice"),
            MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = listOf("Bob", "Alice"),
                previouslyConfirmedSelfLabels = listOf("Alice"),
                selectedSelfSender = ""
            )
        )
    }

    @Test fun appliesExplicitSelectionToMatchingParticipantOnly() {
        assertEquals(
            setOf("ＡＬＩＣＥ"),
            MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = listOf("Bob", "ＡＬＩＣＥ", "Carol"),
                previouslyConfirmedSelfLabels = emptyList(),
                selectedSelfSender = "alice"
            )
        )
    }

    @Test fun keepsMultiplePreviouslyConfirmedAliasesWithoutGuessingNewOnes() {
        assertEquals(
            setOf("Alice", "A. User"),
            MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = listOf("Alice", "A. User", "Bob"),
                previouslyConfirmedSelfLabels = listOf("Alice", "A. User"),
                selectedSelfSender = ""
            )
        )
    }

    @Test fun matchesSavedIdentityNameOnlyByExactNormalizedParticipantLabel() {
        assertEquals(
            setOf("Ａｌｉｃｅ"),
            MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = listOf("Bob", "Ａｌｉｃｅ"),
                previouslyConfirmedSelfLabels = emptyList(),
                selectedSelfSender = "",
                savedIdentityName = "Alice"
            )
        )
        assertTrue(
            MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = listOf("Alice Cooper", "Bob"),
                previouslyConfirmedSelfLabels = emptyList(),
                selectedSelfSender = "",
                savedIdentityName = "Alice"
            ).isEmpty()
        )
    }

    @Test fun previouslyConfirmedMetaAliasTakesPriorityOverSavedNameFallback() {
        assertEquals(
            setOf("A. User"),
            MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = listOf("Alice", "A. User"),
                previouslyConfirmedSelfLabels = listOf("A. User"),
                selectedSelfSender = "",
                savedIdentityName = "Alice"
            )
        )
    }

    @Test fun usesSavedIdentityWhenPreviousAliasesAreAbsentFromNewThread() {
        assertEquals(
            setOf("Alice"),
            MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = listOf("Alice", "Bob"),
                previouslyConfirmedSelfLabels = listOf("Old sender label"),
                selectedSelfSender = "",
                savedIdentityName = "Alice"
            )
        )
    }

    @Test fun invalidExplicitSelectionDoesNotFallBackToSavedIdentity() {
        assertTrue(
            MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = listOf("Alice", "Bob"),
                previouslyConfirmedSelfLabels = emptyList(),
                selectedSelfSender = "Not in this export",
                savedIdentityName = "Alice"
            ).isEmpty()
        )
    }

    @Test fun suppressesAmbiguousPreviouslyConfirmedAliasMatches() {
        assertTrue(
            MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = listOf("Alice", "ＡＬＩＣＥ", "Bob"),
                previouslyConfirmedSelfLabels = listOf("Alice"),
                selectedSelfSender = ""
            ).isEmpty()
        )
    }

    @Test fun doesNotUseSavedIdentityWhenNormalizedParticipantMatchIsAmbiguous() {
        assertTrue(
            MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = listOf("Alice", "ＡＬＩＣＥ", "Bob"),
                previouslyConfirmedSelfLabels = emptyList(),
                selectedSelfSender = "",
                savedIdentityName = "Alice"
            ).isEmpty()
        )
    }

    @Test fun explicitSenderSelectionOverridesSavedIdentityFallback() {
        assertEquals(
            setOf("Bob"),
            MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = listOf("Alice", "Bob"),
                previouslyConfirmedSelfLabels = emptyList(),
                selectedSelfSender = "Bob",
                savedIdentityName = "Alice"
            )
        )
    }

    @Test fun explicitSenderSelectionDoesNotAlsoApplyPreviouslyConfirmedAliases() {
        assertEquals(
            setOf("Bob"),
            MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = listOf("Alice", "Bob"),
                previouslyConfirmedSelfLabels = listOf("Alice"),
                selectedSelfSender = "Bob"
            )
        )
    }

    @Test fun ambiguousPreviousAliasPreventsSavedIdentityFallback() {
        assertTrue(
            MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = listOf("Alice", "ＡＬＩＣＥ", "Bob"),
                previouslyConfirmedSelfLabels = listOf("Alice"),
                selectedSelfSender = "",
                savedIdentityName = "Bob"
            ).isEmpty()
        )
    }

    @Test fun doesNotInferIdentityFromAnUnconfirmedParticipant() {
        assertTrue(
            MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = listOf("Alice", "Bob"),
                previouslyConfirmedSelfLabels = emptyList(),
                selectedSelfSender = ""
            ).isEmpty()
        )
    }

    @Test fun normalizesWhitespaceAndZeroWidthFormattingForMatching() {
        assertEquals(
            setOf("\u200BAlice "),
            MetaSelfIdentityPolicy.resolveSelfLabels(
                participantLabels = listOf("Bob", "\u200BAlice "),
                previouslyConfirmedSelfLabels = listOf("Alice"),
                selectedSelfSender = ""
            )
        )
    }
}
