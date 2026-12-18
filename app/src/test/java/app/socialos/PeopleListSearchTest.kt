package app.socialos

import app.socialos.data.ContactIdentity
import app.socialos.data.ParticipantCandidate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class PeopleListSearchTest {
    private fun person(id: String, name: String) = ContactIdentity(
        contactId = id, displayName = name, createdAt = 1L, updatedAt = 1L
    )

    private fun candidate(sender: String, conversation: String, linked: String? = null) = ParticipantCandidate(
        conversationKey = conversation, conversationLabel = conversation, senderLabel = sender,
        messageCount = 4, linkedContactId = linked?.lowercase(), linkedContactName = linked
    )

    @Test
    fun peopleSearchIsCaseInsensitiveAndTrimsWhitespace() {
        val people = listOf(person("1", "Aarav Sharma"), person("2", "Mira Rao"))
        assertEquals(listOf("1"), filterPeopleByName(people, "  AARAV ").map { it.contactId })
        assertEquals(2, filterPeopleByName(people, " ").size)
        assertEquals(emptyList<String>(), filterPeopleByName(people, "unknown").map { it.contactId })
    }

    @Test
    fun peopleSortingIsStableAcrossDeviceLocalesAndUsesLinkCountFirst() {
        val people = listOf(
            person("a", "Ipek"),
            person("b", "Ada"),
            person("c", "İpek")
        )
        val counts = mapOf("a" to 2, "b" to 1, "c" to 2)
        val previousLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)
            val englishName = sortPeopleForDisplay(people, "name", emptyMap()).map { it.contactId }
            val englishLinked = sortPeopleForDisplay(people, "linked", counts).map { it.contactId }
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val turkishName = sortPeopleForDisplay(people, "name", emptyMap()).map { it.contactId }
            val turkishLinked = sortPeopleForDisplay(people, "linked", counts).map { it.contactId }

            assertEquals(englishName, turkishName)
            assertEquals(englishLinked, turkishLinked)
            assertEquals("b", englishLinked.last())
        } finally {
            Locale.setDefault(previousLocale)
        }
    }

    @Test
    fun participantSearchMatchesSenderConversationAndLinkedPerson() {
        val candidates = listOf(
            candidate("Aarav", "Family group"),
            candidate("Unknown", "Project team", "Mira Rao"),
            candidate("Kabir", "Weekend plan")
        )
        assertEquals(listOf("Aarav"), filterParticipantCandidates(candidates, "AARAV").map { it.senderLabel })
        assertEquals(listOf("Unknown"), filterParticipantCandidates(candidates, "mira").map { it.senderLabel })
        assertEquals(listOf("Aarav"), filterParticipantCandidates(candidates, "family").map { it.senderLabel })
        assertEquals(3, filterParticipantCandidates(candidates, " ").size)
        assertEquals(listOf("Aarav", "Kabir"), filterParticipantCandidates(candidates, " ", onlyUnlinked = true).map { it.senderLabel })
        assertEquals(listOf("Aarav"), filterParticipantCandidates(candidates, "family", onlyUnlinked = true).map { it.senderLabel })
    }
}


class PeopleListLoadStateTest {
    @org.junit.Test fun loadingIsNotReportedAsAnEmptyPeopleList() {
        org.junit.Assert.assertEquals(
            PeopleListState.LOADING,
            resolvePeopleListState(loaded = false, hasError = false, peopleCount = 0)
        )
    }

    @org.junit.Test fun loadFailureIsNotReportedAsAnEmptyPeopleList() {
        org.junit.Assert.assertEquals(
            PeopleListState.ERROR,
            resolvePeopleListState(loaded = true, hasError = true, peopleCount = 0)
        )
    }

    @org.junit.Test fun successfulEmptyAndPopulatedStatesRemainDistinct() {
        org.junit.Assert.assertEquals(
            PeopleListState.EMPTY,
            resolvePeopleListState(loaded = true, hasError = false, peopleCount = 0)
        )
        org.junit.Assert.assertEquals(
            PeopleListState.CONTENT,
            resolvePeopleListState(loaded = true, hasError = false, peopleCount = 2)
        )
    }
}
