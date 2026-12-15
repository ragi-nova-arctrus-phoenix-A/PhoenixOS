package app.socialos

import app.socialos.data.ContactIdentity
import app.socialos.data.RelationshipLink
import androidx.compose.ui.geometry.Offset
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
    fun relationshipTypeFilterShowsOnlyPeopleConnectedByThatType() {
        val people = listOf(person("a", "Aarav"), person("b", "Mira"), person("c", "Kabir"), person("d", "Nisha"))
        val links = listOf(
            link("a", "b"),
            link("b", "c").copy(relationshipLabel = "Family"),
            link("c", "d").copy(relationshipLabel = "Family")
        )
        val projection = relationshipMapProjection(people, links, "", "Family")
        assertEquals(listOf("b", "c", "d"), projection.people.map { it.contactId })
        assertEquals(2, projection.links.size)
        assertTrue(projection.links.all { it.relationshipLabel == "Family" })
    }

    @Test
    fun searchWithRelationshipFilterKeepsMatchingPersonAndOnlyFilteredNeighbours() {
        val people = listOf(person("a", "Aarav"), person("b", "Mira"), person("c", "Kabir"))
        val links = listOf(
            link("a", "b"),
            link("a", "c").copy(relationshipLabel = "Family")
        )
        val projection = relationshipMapProjection(people, links, "Aarav", "Family")
        assertEquals(listOf("a", "c"), projection.people.map { it.contactId })
        assertEquals(1, projection.links.size)
        assertEquals("Family", projection.links.single().relationshipLabel)
    }

    @Test
    fun unknownRelationshipFilterReturnsNoPeopleAndBlankFilterRetainsBoundedFirstPage() {
        val people = (1..20).map { person("id-$it", "Person $it") }
        val links = listOf(link("id-1", "id-2"))
        assertTrue(relationshipMapProjection(people, links, "", "Colleague").people.isEmpty())
        assertEquals(18, relationshipMapProjection(people, links, "", "All").people.size)
    }

    @Test
    fun mapPanAndZoomTransformIsCenteredAndClamped() {
        val center = Offset(100f, 100f)
        assertEquals(Offset(150f, 100f), transformRelationshipMapPoint(Offset(125f, 100f), center, 2f, Offset.Zero))
        assertEquals(Offset(135f, 90f), transformRelationshipMapPoint(Offset(125f, 100f), center, 2f, Offset(10f, -10f)))
        assertEquals(Offset(116.25f, 100f), transformRelationshipMapPoint(Offset(125f, 100f), center, 0f, Offset.Zero))
        assertEquals(Offset(175f, 100f), transformRelationshipMapPoint(Offset(125f, 100f), center, 5f, Offset.Zero))
    }

    @Test
    fun searchReturnsEmptyForUnknownNameAndHonoursNodeLimit() {
        val people = listOf(person("a", "Aarav"), person("b", "Mira"), person("c", "Kabir"))
        assertTrue(relationshipMapVisiblePeople(people, listOf(link("a", "b")), "unknown").isEmpty())
        assertEquals(1, relationshipMapVisiblePeople(people, listOf(link("a", "b")), "Aarav", maxNodes = 1).size)
    }
}
