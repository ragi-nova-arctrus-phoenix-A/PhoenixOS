package app.socialos.intelligence

import app.socialos.data.SocialMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplicitMentionEvidenceDetectorTest {
    private fun message(
        id: Long,
        body: String,
        outgoing: Boolean = false,
        sender: String = "Alex"
    ) = SocialMessage(id, "test", sender, body, id * 100L, "group-chat", outgoing)

    @Test fun resolvesOnlyExactConfirmedAtAliases() {
        val result = ExplicitMentionEvidenceDetector.detect(
            listOf(message(1, "Thanks @sam_dev, see you tomorrow.")),
            listOf(ConfirmedMentionAlias("person-sam", "sam_dev"))
        )
        assertEquals(1, result.size)
        assertEquals("person-sam", result.single().mentionedContactId)
        assertEquals(1L, result.single().messageId)
        assertEquals("group-chat", result.single().conversationKey)
        assertEquals("Alex", result.single().authorLabel)
    }

    @Test fun leavesSharedAliasesAmbiguousInsteadOfChoosingOnePerson() {
        val result = ExplicitMentionEvidenceDetector.detect(
            listOf(message(2, "Hey @sam, can you check this?")),
            listOf(
                ConfirmedMentionAlias("person-sam-a", "sam"),
                ConfirmedMentionAlias("person-sam-b", "@Sam")
            )
        )
        assertEquals(1, result.size)
        assertTrue(result.single().mentionedContactId == null)
        assertEquals(setOf("person-sam-a", "person-sam-b"), result.single().ambiguousContactIds)
        assertFalse(result.single().isResolved)
    }

    @Test fun ignoresUnknownAliasesNamesWithoutAtAndOutgoingMessages() {
        val result = ExplicitMentionEvidenceDetector.detect(
            listOf(
                message(3, "Sam said hello."),
                message(4, "Hi @unknown."),
                message(5, "I mentioned @sam_dev.", outgoing = true)
            ),
            listOf(ConfirmedMentionAlias("person-sam", "sam_dev"))
        )
        assertTrue(result.isEmpty())
    }

    @Test fun rejectsInvalidMessageIdsAndDeduplicatesRepeatedSameToken() {
        val result = ExplicitMentionEvidenceDetector.detect(
            listOf(
                message(0, "Hi @sam_dev."),
                message(6, "Hi @sam_dev and @sam_dev.")
            ),
            listOf(ConfirmedMentionAlias("person-sam", "sam_dev"))
        )
        assertEquals(1, result.size)
        assertEquals(6L, result.single().messageId)
    }

    @Test fun aliasMatchingIsCaseInsensitiveButDoesNotUseSubstringMatches() {
        val result = ExplicitMentionEvidenceDetector.detect(
            listOf(message(7, "@SAM_DEV and @sam_dev_extra")),
            listOf(ConfirmedMentionAlias("person-sam", "sam_dev"))
        )
        assertEquals(1, result.size)
        assertEquals("person-sam", result.single().mentionedContactId)
        assertEquals("SAM_DEV", result.single().token)
    }

    @Test fun doesNotTreatEmailAddressSuffixesAsMentions() {
        val result = ExplicitMentionEvidenceDetector.detect(
            listOf(message(8, "Write to user@sam and user@sam_dev.")),
            listOf(
                ConfirmedMentionAlias("person-sam", "sam"),
                ConfirmedMentionAlias("person-sam-dev", "sam_dev")
            )
        )
        assertTrue(result.isEmpty())
    }

    @Test fun recognisesHandleBeforeSentenceFinalPunctuation() {
        val result = ExplicitMentionEvidenceDetector.detect(
            listOf(message(10, "Please ask @sam.")),
            listOf(ConfirmedMentionAlias("person-sam", "sam"))
        )
        assertEquals(1, result.size)
        assertEquals("sam", result.single().token)
    }
}
