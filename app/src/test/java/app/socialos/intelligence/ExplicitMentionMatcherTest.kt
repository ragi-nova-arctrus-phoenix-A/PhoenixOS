package app.socialos.intelligence

import app.socialos.data.SocialMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplicitMentionMatcherTest {
    private fun message(body: String) = SocialMessage(
        id = 42L,
        platform = "WhatsApp",
        sender = "Asha",
        body = body,
        receivedAt = 1_700_000_000_000L,
        conversationKey = "chat-1",
        isOutgoing = false
    )

    @Test
    fun matchesExactNamesWithUnicodeWordBoundaries() {
        val matches = ExplicitMentionMatcher.find(
            message("I spoke with Asha and Rohan yesterday."),
            authorContactId = "person-a",
            aliases = listOf(
                ExplicitMentionAlias("person-a", "Asha"),
                ExplicitMentionAlias("person-b", "Rohan")
            )
        )
        assertEquals(listOf("person-b"), matches.map { it.mentionedContactId })
        assertEquals("Rohan", matches.single().matchedAlias)
        assertEquals(42L, matches.single().messageId)
        assertEquals("chat-1", matches.single().conversationKey)
    }

    @Test
    fun ignoresSubstringMatchesInsideLongerWords() {
        val matches = ExplicitMentionMatcher.find(
            message("Rohan's note mentioned Roh and Rohan2."),
            "author",
            listOf(ExplicitMentionAlias("target", "Rohan"))
        )
        assertEquals(1, matches.size)
        assertEquals("Rohan", matches.single().matchedAlias)
    }

    @Test
    fun discardsAliasesSharedByDifferentPeople() {
        val matches = ExplicitMentionMatcher.find(
            message("Sam said hello."),
            "author",
            listOf(
                ExplicitMentionAlias("person-a", "Sam"),
                ExplicitMentionAlias("person-b", " sam ")
            )
        )
        assertTrue(matches.isEmpty())
    }

    @Test
    fun doesNotReturnTheAuthorAsTheirOwnMention() {
        val matches = ExplicitMentionMatcher.find(
            message("Asha will join us."),
            "person-a",
            listOf(ExplicitMentionAlias("person-a", "Asha"))
        )
        assertTrue(matches.isEmpty())
    }

    @Test
    fun prefersLongestOverlappingAliasAndKeepsRepeatedNonOverlappingMentions() {
        val matches = ExplicitMentionMatcher.find(
            message("Samira met Sam, then Sam again."),
            "author",
            listOf(
                ExplicitMentionAlias("sam", "Sam"),
                ExplicitMentionAlias("samira", "Samira")
            )
        )
        assertEquals(listOf("Samira", "Sam", "Sam"), matches.map { it.matchedAlias })
        assertEquals(listOf("samira", "sam", "sam"), matches.map { it.mentionedContactId })
    }

    @Test
    fun rejectsInvalidMessageAndBlankIdentity() {
        val invalid = message("Rohan called.")
        assertTrue(ExplicitMentionMatcher.find(invalid.copy(id = 0L), "author",
            listOf(ExplicitMentionAlias("target", "Rohan"))).isEmpty())
        assertTrue(ExplicitMentionMatcher.find(invalid, "", 
            listOf(ExplicitMentionAlias("target", "Rohan"))).isEmpty())
    }

    @Test
    fun compiledMatcherCanBeReusedAcrossPagesAndKeepsEachMessagesProvenance() {
        val matcher = ExplicitMentionMatcher.compile(
            authorContactId = "author",
            aliases = listOf(ExplicitMentionAlias("target", "Rohan"))
        )
        val first = matcher.find(message("Rohan called yesterday."))
        val second = matcher.find(
            message("I spoke to Rohan again.").copy(id = 43L, conversationKey = "chat-2")
        )

        assertEquals(42L, first.single().messageId)
        assertEquals("chat-1", first.single().conversationKey)
        assertEquals(43L, second.single().messageId)
        assertEquals("chat-2", second.single().conversationKey)
        assertEquals("author", second.single().authorContactId)
    }
}
