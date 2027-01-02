package app.socialos

import app.socialos.data.ContactIdentity
import app.socialos.data.RelationshipLink
import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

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
    fun relationshipMapPagesThroughEverySavedPersonWithoutRepeatingNodes() {
        val people = (1..40).map { person("id-$it", "Person $it") }
        val links = listOf(
            link("id-18", "id-19"),
            link("id-19", "id-20"),
            link("id-37", "id-38")
        )

        val first = relationshipMapProjection(people, links, "", "All", maxNodes = 18, startIndex = 0)
        val second = relationshipMapProjection(people, links, "", "All", maxNodes = 18, startIndex = 18)
        val third = relationshipMapProjection(people, links, "", "All", maxNodes = 18, startIndex = 36)

        assertEquals((1..18).map { "id-$it" }, first.people.map { it.contactId })
        assertEquals((19..36).map { "id-$it" }, second.people.map { it.contactId })
        assertEquals((37..40).map { "id-$it" }, third.people.map { it.contactId })
        assertTrue(first.people.map { it.contactId }.intersect(second.people.map { it.contactId }.toSet()).isEmpty())
        assertTrue(second.people.map { it.contactId }.intersect(third.people.map { it.contactId }.toSet()).isEmpty())
        assertTrue(first.links.isEmpty())
        assertEquals(listOf("id-19" to "id-20"), second.links.map { it.personAId to it.personBId })
        assertEquals(listOf("id-37" to "id-38"), third.links.map { it.personAId to it.personBId })
    }

    @Test
    fun relationshipMapPagingAlsoAppliesAfterSearchAndRelationshipFiltering() {
        val people = (1..24).map { person("id-$it", "Alex $it") }
        val links = (1..23).map { link("id-$it", "id-${it + 1}").copy(relationshipLabel = if (it % 2 == 0) "Family" else "Friend") }

        val allMatches = relationshipMapProjection(people, links, "Alex", "Family", maxNodes = 24)
        val secondPage = relationshipMapProjection(people, links, "Alex", "Family", maxNodes = 18, startIndex = 18)

        assertEquals(24, allMatches.people.size)
        assertEquals(6, secondPage.people.size)
        assertEquals(listOf("id-19", "id-20", "id-21", "id-22", "id-23", "id-24"), secondPage.people.map { it.contactId })
        assertTrue(secondPage.links.all { it.relationshipLabel == "Family" })
    }

    @Test
    fun offPageConnectionCountIncludesOnlyUniqueValidFilteredLinks() {
        val people = (1..20).map { person("id-$it", "Person $it") }
        val visible = people.take(18)
        val links = listOf(
            link("id-1", "id-19"),
            link("id-19", "id-1"),
            link("id-2", "id-3"),
            link("id-5", "id-20").copy(relationshipLabel = "Family"),
            link("id-1", "id-1"),
            link("", "id-20")
        )

        assertEquals(2, relationshipMapOffPageConnectionCount(visible, links))
        assertEquals(1, relationshipMapOffPageConnectionCount(visible, links, "Family"))
        assertEquals(0, relationshipMapOffPageConnectionCount(visible, links, "Colleague"))
        assertEquals(0, relationshipMapOffPageConnectionCount(emptyList(), links))
    }

    @Test
    fun selectedPersonShowsOnlyDistinctValidConfirmedNeighboursInNameOrder() {
        val people = listOf(
            person("a", "Aarav"),
            person("b", "Mira"),
            person("c", "Kabir"),
            person("d", "Nisha")
        )
        val links = listOf(
            link("a", "b"),
            link("b", "a"),
            link("b", "c").copy(relationshipLabel = "Family", note = "Cousin"),
            link("c", "c"),
            link("", "b"),
            link("d", "a")
        )

        val neighbours = relationshipMapNeighbours("b", people, links)

        assertEquals(listOf("Aarav", "Kabir"), neighbours.map { it.person.displayName })
        assertEquals(listOf("Friend", "Family"), neighbours.map { it.relationship.relationshipLabel })
        assertEquals("Cousin", neighbours.last().relationship.note)
        assertTrue(relationshipMapNeighbours("missing", people, links).isEmpty())
        assertTrue(relationshipMapNeighbours("", people, links).isEmpty())
    }

    @Test
    fun profileHandoffFindsCorrectMapPageForPeopleBeyondFirstPage() {
        val people = (1..40).map { person("id-$it", "Person $it") }

        assertEquals(0, relationshipMapPageForContact(people, "id-1"))
        assertEquals(0, relationshipMapPageForContact(people, "id-18"))
        assertEquals(1, relationshipMapPageForContact(people, "id-19"))
        assertEquals(2, relationshipMapPageForContact(people, "id-40"))
        assertEquals(null, relationshipMapPageForContact(people, "missing"))
        assertEquals(null, relationshipMapPageForContact(people, ""))
        assertEquals(null, relationshipMapPageForContact(people, "id-1", pageSize = 0))
    }

    @Test
    fun mapPanAndZoomTransformIsCenteredAndClamped() {
        val center = Offset(100f, 100f)
        assertEquals(Offset(150f, 100f), transformRelationshipMapPoint(Offset(125f, 100f), center, 2f, Offset.Zero))
        assertEquals(Offset(160f, 90f), transformRelationshipMapPoint(Offset(125f, 100f), center, 2f, Offset(10f, -10f)))
        assertEquals(Offset(116.25f, 100f), transformRelationshipMapPoint(Offset(125f, 100f), center, 0f, Offset.Zero))
        assertEquals(Offset(175f, 100f), transformRelationshipMapPoint(Offset(125f, 100f), center, 5f, Offset.Zero))
    }

    @Test
    fun accessibilityDescriptionExplainsVisibleNetworkAndSelection() {
        val people = listOf(person("a", "Aarav"), person("b", "Mira"), person("c", "Kabir"))
        val links = listOf(link("a", "b"), link("b", "a"), link("b", "c"), link("c", "c"))

        val unselected = relationshipMapAccessibilityDescription(people, links, null)
        assertTrue(unselected.contains("3 people and 2 confirmed person-to-person connections"))
        assertTrue(unselected.contains("No person is selected."))
        assertTrue(unselected.contains("Select a person list below"))

        val selected = relationshipMapAccessibilityDescription(people, links, "b")
        assertTrue(selected.contains("Mira is selected and shown at the centre."))
    }
    @Test
    fun searchReturnsEmptyForUnknownNameAndHonoursNodeLimit() {
        val people = listOf(person("a", "Aarav"), person("b", "Mira"), person("c", "Kabir"))
        assertTrue(relationshipMapVisiblePeople(people, listOf(link("a", "b")), "unknown").isEmpty())
        assertEquals(1, relationshipMapVisiblePeople(people, listOf(link("a", "b")), "Aarav", maxNodes = 1).size)
    }

    @Test
    fun honeycombCoordinatesFormTwoCompleteStableHexagonalRings() {
        val coordinates = relationshipHoneycombCoordinates()
        assertEquals(18, coordinates.size)
        assertEquals(18, coordinates.distinct().size)
        assertEquals(listOf(1 to 0, 0 to 1, -1 to 1, -1 to 0, 0 to -1, 1 to -1), coordinates.take(6))
        assertEquals(12, coordinates.drop(6).size)
        assertTrue(coordinates.all { (q, r) ->
            maxOf(kotlin.math.abs(q), kotlin.math.abs(r), kotlin.math.abs(q + r)) in 1..2
        })
        assertEquals(coordinates, relationshipHoneycombCoordinates(18))
    }

    @Test
    fun honeycombCoordinatesRespectRequestedNodeBound() {
        assertTrue(relationshipHoneycombCoordinates(0).isEmpty())
        assertEquals(1, relationshipHoneycombCoordinates(1).size)
        assertEquals(6, relationshipHoneycombCoordinates(6).size)
        assertEquals(10, relationshipHoneycombCoordinates(10).size)
        assertEquals(18, relationshipHoneycombCoordinates(100).size)
    }


    @Test
    fun neighbourOrderingDoesNotDependOnDeviceLocale() {
        val people = listOf(
            person("a", "Iris"),
            person("b", "Ada"),
            person("c", "İpek")
        )
        val links = listOf(link("selected", "a"), link("selected", "b"), link("selected", "c"))
        val previousLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)
            val englishOrder = relationshipMapNeighbours("selected", people, links).map { it.person.contactId }
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val turkishOrder = relationshipMapNeighbours("selected", people, links).map { it.person.contactId }
            assertEquals(listOf("b", "a", "c"), englishOrder)
            assertEquals(englishOrder, turkishOrder)
        } finally {
            Locale.setDefault(previousLocale)
        }
    }


    @Test
    fun selectedPersonFocusEmphasisesOnlyTheirConfirmedNeighbours() {
        val links = listOf(
            link("a", "b"),
            link("a", "c"),
            link("b", "c")
        )
        assertEquals(1f, relationshipMapNodeEmphasis("a", "a", links))
        assertEquals(1f, relationshipMapNodeEmphasis("b", "a", links))
        assertEquals(1f, relationshipMapNodeEmphasis("c", "a", links))
        assertEquals(0.28f, relationshipMapNodeEmphasis("d", "a", links))
        assertEquals(1f, relationshipMapLinkEmphasis(links[0], "a"))
        assertEquals(0.16f, relationshipMapLinkEmphasis(links[2], "a"))
        assertEquals(1f, relationshipMapLinkEmphasis(links[2], null))
    }

    @Test
    fun selectedPersonBecomesTheHoneycombFocalNodeWithoutReorderingOthers() {
        val people = listOf(
            person("a", "Aarav"),
            person("b", "Mira"),
            person("c", "Kabir")
        )

        assertEquals(listOf("b", "a", "c"), relationshipMapFocalOrder(people, "b").map { it.contactId })
        assertEquals(listOf("a", "b", "c"), relationshipMapFocalOrder(people, null).map { it.contactId })
        assertEquals(listOf("a", "b", "c"), relationshipMapFocalOrder(people, "missing").map { it.contactId })
        assertEquals(emptyList<ContactIdentity>(), relationshipMapFocalOrder(emptyList(), "missing"))
    }


    @Test
    fun youRemainsTheMapCentreUntilAVisiblePersonIsSelected() {
        val people = listOf(person("a", "Aarav"), person("b", "Mira"))

        assertTrue(!relationshipMapHasFocalPerson(people, null))
        assertTrue(relationshipMapHasFocalPerson(people, "b"))
        assertTrue(!relationshipMapHasFocalPerson(people, "not-visible"))
    }

}
