package app.socialos

import app.socialos.data.ContactIdentity
import app.socialos.data.RelationshipLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RelationshipMapSearchTest {
    private fun person(id: String, name: String) = ContactIdentity(
        contactId = id,
        displayName = name,
        createdAt = 1L,
        updatedAt = 1L
    )

    private fun link(a: String, b: String) = RelationshipLink(
        personAId = a,
        personBId = b,
        relationshipLabel = "Friend",
        note = "",
        createdAt = 1L
    )

    @Test
    fun searchIncludesMatchingPeopleAndDirectConfirmedNeighboursOnly() {
        val people = listOf(
            person("a", "Aarav"),
            person("b", "Mira"),
            person("c", "Kabir"),
            person("d", "Nisha")
        )
        val links = listOf(link("a", "b"), link("b", "c"))
        val visible = relationshipMapVisiblePeople(people, links, "  MIRA  ")
        assertEquals(listOf("b", "a", "c"), visible.map { it.contactId })
        assertTrue(visible.none { it.contactId == "d" })
    }

    @Test
    fun blankSearchKeepsTheBoundedInitialPeopleList() {
        val people = (1..20).map { person("id-$it", "Person $it") }
        assertEquals(18, relationshipMapVisiblePeople(people, emptyList(), " ").size)
    }

    @Test
    fun searchReturnsEmptyForUnknownNameAndHonoursNodeLimit() {
        val people = listOf(person("a", "Aarav"), person("b", "Mira"), person("c", "Kabir"))
        assertTrue(relationshipMapVisiblePeople(people, listOf(link("a", "b")), "unknown").isEmpty())
        assertEquals(1, relationshipMapVisiblePeople(people, listOf(link("a", "b")), "Aarav", maxNodes = 1).size)
    }
}
