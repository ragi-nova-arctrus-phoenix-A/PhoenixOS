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
                previouslyConfirmedSelfSenderLabels = listOf("Alice"),
                preferredIdentityName = "Phoenix User"
            )
        )
    }

    @Test fun matchesPreferredIdentityNameWithUnicodeCompatibilityAndCaseDifferences() {
        assertEquals(
            "ＡＬＩＣＥ",
            WhatsAppSelfIdentityMatcher.findConfirmedSelfSender(
                incomingSenderLabels = listOf("Bob", "ＡＬＩＣＥ"),
                previouslyConfirmedSelfSenderLabels = emptyList(),
                preferredIdentityName = "alice"
            )
        )
    }

    @Test fun doesNotGuessWhenMultipleIncomingLabelsMatchKnownSelfAliases() {
        assertNull(
            WhatsAppSelfIdentityMatcher.findConfirmedSelfSender(
                incomingSenderLabels = listOf("Alice", "A. User"),
                previouslyConfirmedSelfSenderLabels = listOf("Alice", "A. User"),
                preferredIdentityName = null
            )
        )
    }

    @Test fun returnsNullWhenNoConfirmedAliasMatches() {
        assertNull(
            WhatsAppSelfIdentityMatcher.findConfirmedSelfSender(
                incomingSenderLabels = listOf("Bob", "Carol"),
                previouslyConfirmedSelfSenderLabels = listOf("Alice"),
                preferredIdentityName = "Phoenix User"
            )
        )
    }

    @Test fun ignoresZeroWidthFormattingCharactersAndWhitespaceDifferences() {
        assertEquals(
            " Alice ",
            WhatsAppSelfIdentityMatcher.findConfirmedSelfSender(
                incomingSenderLabels = listOf(" Bob ", "\u200BAlice "),
                previouslyConfirmedSelfSenderLabels = listOf("Alice"),
                preferredIdentityName = null
            )
        )
    }
}
