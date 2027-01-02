package app.socialos

import app.socialos.data.ContactIdentity
import app.socialos.data.ContactMessagePreview
import app.socialos.intelligence.ExplicitMentionAlias
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplicitMentionProfileSummaryTest {
    private val author = ContactIdentity("author", "Asha", 1L, 1L)
    private val rohan = ContactIdentity("rohan", "Rohan", 1L, 1L)
    private val sam = ContactIdentity("sam", "Sam", 1L, 1L)

    private fun row(id: Long, body: String) = ContactMessagePreview(
        messageId = id,
        conversationKey = "chat",
        platform = "WhatsApp",
        conversationLabel = "Friends",
        sender = "Asha",
        body = body,
        receivedAt = 1_700_000_000_000L + id,
        isOutgoing = false
    )

    @Test
    fun groupsExactMentionsByPersonAndRetainsSourceLinkedExamples() {
        val summaries = summarizeExplicitMentions(
            "author",
            listOf(row(1, "Rohan was here."), row(2, "I called Sam and Rohan."), row(3, "Rohan again.")),
            listOf(ExplicitMentionAlias("rohan", "Rohan"), ExplicitMentionAlias("sam", "Sam")),
            listOf(author, rohan, sam)
        )
        assertEquals(listOf("rohan", "sam"), summaries.map { it.contactId })
        assertEquals(listOf(3, 1), summaries.map { it.mentionCount })
        assertEquals(listOf(1L, 2L, 3L), summaries.first().examples.map { it.messageId })
    }

    @Test
    fun ambiguousAliasIsNotShownAsAnAttribution() {
        val summaries = summarizeExplicitMentions(
            "author",
            listOf(row(1, "Sam mentioned this.")),
            listOf(ExplicitMentionAlias("sam", "Sam"), ExplicitMentionAlias("other", " sam ")),
            listOf(author, sam, ContactIdentity("other", "Other", 1L, 1L))
        )
        assertTrue(summaries.isEmpty())
    }

    @Test
    fun excludesOutgoingMessagesFromPersonMentionActivity() {
        val outgoing = row(1, "Rohan is coming.").copy(isOutgoing = true)
        val summaries = summarizeExplicitMentions(
            "author",
            listOf(outgoing),
            listOf(ExplicitMentionAlias("author", "Asha"), ExplicitMentionAlias("rohan", "Rohan")),
            listOf(author, rohan)
        )
        // Outgoing messages are not attributed to the selected person as authored activity.
        assertTrue(summaries.isEmpty())
    }

    @Test
    fun capsExamplesWithoutCappingTheFullHistoryCount() {
        val summaries = summarizeExplicitMentions(
            "author",
            (1L..8L).map { row(it, "Rohan was mentioned.") },
            listOf(ExplicitMentionAlias("rohan", "Rohan")),
            listOf(author, rohan),
            maxExamplesPerPerson = 2
        )
        assertEquals(8, summaries.single().mentionCount)
        assertEquals(2, summaries.single().examples.size)
    }
    @Test
    fun capsVisibleMentionTargetsToKeepPeopleProfileCompact() {
        val people = (1..20).map { index ->
            ContactIdentity("person-$index", "Person $index", 1L, 1L)
        }
        val aliases = people.map { ExplicitMentionAlias(it.contactId, it.displayName) }
        val messages = people.mapIndexed { index, person -> row(index.toLong() + 1L, "${person.displayName} joined.") }

        val summaries = summarizeExplicitMentions("author", messages, aliases, listOf(author) + people)

        assertEquals(MAX_PROFILE_MENTION_SUMMARIES, summaries.size)
        assertTrue(summaries.all { it.mentionCount == 1 })
    }

}
