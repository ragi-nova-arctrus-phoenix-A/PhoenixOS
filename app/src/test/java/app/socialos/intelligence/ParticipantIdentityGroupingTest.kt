package app.socialos.intelligence

import app.socialos.data.ContactIdentity
import app.socialos.data.ParticipantCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParticipantIdentityGroupingTest {
    private fun candidate(
        conversationKey: String,
        sender: String = "Aarav Mehta",
        linkedContactId: String? = null
    ) = ParticipantCandidate(
        conversationKey = conversationKey,
        conversationLabel = "Chat $conversationKey",
        senderLabel = sender,
        messageCount = 12,
        linkedContactId = linkedContactId,
        linkedContactName = null
    )

    @Test
    fun groupsExactFullNamesAcrossDifferentConversations() {
        val groups = suggestParticipantIdentityGroups(
            listOf(candidate("wa-1"), candidate("telegram-2")),
            emptyList()
        )

        assertEquals(1, groups.size)
        assertEquals("Aarav Mehta", groups.single().senderLabel)
        assertEquals(2, groups.single().conversationCount)
        assertEquals(24, groups.single().messageCount)
        assertNull(groups.single().matchingContactId)
    }

    @Test
    fun normalizesCaseSpacingAndDiacriticsWithoutFuzzyMerging() {
        val groups = suggestParticipantIdentityGroups(
            listOf(
                candidate("wa-1", "José  García"),
                candidate("telegram-2", "Jose Garcia"),
                candidate("signal-3", "Jose Garci")
            ),
            emptyList()
        )

        assertEquals(1, groups.size)
        assertEquals(2, groups.single().conversationCount)
    }

    @Test
    fun doesNotSuggestSingleWordOrGenericSenderLabels() {
        val groups = suggestParticipantIdentityGroups(
            listOf(
                candidate("wa-1", "Mom"),
                candidate("wa-2", "Mom"),
                candidate("tg-1", "Admin"),
                candidate("tg-2", "Admin"),
                candidate("d-1", "Deleted Account"),
                candidate("d-2", "Deleted Account")
            ),
            emptyList()
        )

        assertTrue(groups.isEmpty())
    }

    @Test
    fun ignoresAlreadyLinkedRowsAndRequiresDistinctConversations() {
        val groups = suggestParticipantIdentityGroups(
            listOf(
                candidate("wa-1"),
                candidate("wa-1"),
                candidate("tg-2", linkedContactId = "person-1")
            ),
            emptyList()
        )

        assertTrue(groups.isEmpty())
    }

    @Test
    fun resolvesOnlyOneExactExistingContact() {
        val person = ContactIdentity("person-1", "Aarav Mehta", 1L, 1L)
        val groups = suggestParticipantIdentityGroups(
            listOf(candidate("wa-1"), candidate("tg-2")),
            listOf(person)
        )

        assertEquals("person-1", groups.single().matchingContactId)
    }

    @Test
    fun suppressesSuggestionWhenSeveralSavedPeopleShareTheName() {
        val people = listOf(
            ContactIdentity("person-1", "Aarav Mehta", 1L, 1L),
            ContactIdentity("person-2", "Aarav Mehta", 2L, 2L)
        )
        val groups = suggestParticipantIdentityGroups(
            listOf(candidate("wa-1"), candidate("tg-2")),
            people
        )

        assertTrue(groups.isEmpty())
    }
}
