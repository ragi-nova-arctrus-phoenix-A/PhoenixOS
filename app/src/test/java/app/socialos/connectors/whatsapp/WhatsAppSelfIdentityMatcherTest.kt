package app.socialos.connectors.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WhatsAppSelfIdentityMatcherTest {
    @Test fun reusesPreviouslyConfirmedSenderAliasWithoutAnotherPrompt() {
        assertEquals(
            "Alice",
            WhatsAppSelfIdentityMatcher.findConfirmedSelfSender(
                incomingSenderLabels = listOf("Bob", "Alice"),
                previouslyConfirmedSelfSenderLabels = listOf("Alice")
            )
        )
    }

    @Test fun matchesUnicodeCompatibilityAndCaseVariantsOfConfirmedAlias() {
        assertEquals(
            "ＡＬＩＣＥ",
            WhatsAppSelfIdentityMatcher.findConfirmedSelfSender(
                incomingSenderLabels = listOf("Bob", "ＡＬＩＣＥ"),
                previouslyConfirmedSelfSenderLabels = listOf("alice")
            )
        )
    }

    @Test fun doesNotGuessWhenMultipleIncomingLabelsMatchKnownSelfAliases() {
        assertNull(
            WhatsAppSelfIdentityMatcher.findConfirmedSelfSender(
                incomingSenderLabels = listOf("Alice", "A. User"),
                previouslyConfirmedSelfSenderLabels = listOf("Alice", "A. User")
            )
        )
    }

    @Test fun returnsNullWhenNoConfirmedAliasMatches() {
        assertNull(
            WhatsAppSelfIdentityMatcher.findConfirmedSelfSender(
                incomingSenderLabels = listOf("Bob", "Carol"),
                previouslyConfirmedSelfSenderLabels = listOf("Alice")
            )
        )
    }

    @Test fun normalizesForMatchingButPreservesOriginalIncomingLabel() {
        val originalLabel = "\u200BAlice "
        assertEquals(
            originalLabel,
            WhatsAppSelfIdentityMatcher.findConfirmedSelfSender(
                incomingSenderLabels = listOf(" Bob ", originalLabel),
                previouslyConfirmedSelfSenderLabels = listOf("Alice")
            )
        )
    }
}
