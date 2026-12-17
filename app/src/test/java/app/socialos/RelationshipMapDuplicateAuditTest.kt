package app.socialos

import app.socialos.data.RelationshipLink
import org.junit.Assert.assertEquals
import org.junit.Test

class RelationshipMapDuplicateAuditTest {
    private fun link(a: String, b: String, label: String = "Friend") = RelationshipLink(
        personAId = a,
        personBId = b,
        relationshipLabel = label,
        note = "",
        createdAt = 1L
    )

    @Test
    fun mapDisplaysOneEdgeForReverseOrderedDuplicateRecords() {
        val original = link("z", "a", "Friend")
        val duplicate = link("a", "z", "Colleague")
        val unrelated = link("b", "c")
        assertEquals(
            listOf(original, unrelated),
            relationshipMapDisplayLinks(listOf(original, duplicate, unrelated))
        )
    }

    @Test
    fun duplicateCountsGroupBothEndpointOrders() {
        val counts = relationshipPairDuplicateCounts(
            listOf(link("z", "a"), link("a", "z"), link("b", "c"), link("b", "c"))
        )
        assertEquals(2, counts.size)
        assertEquals(2, counts["a" to "z"])
        assertEquals(2, counts["b" to "c"])
    }

    @Test
    fun singleAndMalformedPairsAreNotReportedAsDuplicates() {
        val links = listOf(link("a", "b"), link("", "b"), link("self", "self"))
        assertEquals(emptyMap<Pair<String, String>, Int>(), relationshipPairDuplicateCounts(links))
    }

    @Test
    fun mapOmitsBlankAndSelfRelationshipEdgesButAuditCanCountThem() {
        val valid = link("a", "b")
        val malformed = listOf(link("", "b"), link("self", "self"), link(" ", "c"))
        assertEquals(listOf(valid), relationshipMapDisplayLinks(listOf(valid) + malformed))
        assertEquals(3, invalidRelationshipRecordCount(malformed))
    }

    @Test
    fun accessiblePersonPickerSummaryCountsDirectLinksInEitherDirection() {
        val links = listOf(link("self", "a"), link("b", "self"), link("self", "self"), link("other", "x"))
        assertEquals(2, confirmedRelationshipCountForPerson("self", links))
    }

    @Test
    fun accessibleConnectionCountExcludesBlankEndpointRecords() {
        val links = listOf(link("person", "a"), link("person", ""), link("", "person"))
        assertEquals(1, confirmedRelationshipCountForPerson("person", links))
    }

    @Test
    fun blankPersonIdHasNoConfirmedRelationshipCount() {
        assertEquals(0, confirmedRelationshipCountForPerson("", listOf(link("", "a"))))
    }

    @Test
    fun invalidRelationshipCountDoesNotIncludeValidDuplicatePairs() {
        val links = listOf(link("a", "b"), link("b", "a"), link("x", "x"))
        assertEquals(1, invalidRelationshipRecordCount(links))
    }

    @Test
    fun exactDuplicateRowsAreCollapsedForMapButRetainedForReviewCount() {
        val duplicate = link("a", "b")
        assertEquals(listOf(duplicate), relationshipMapDisplayLinks(listOf(duplicate, duplicate)))
        assertEquals(2, relationshipPairDuplicateCounts(listOf(duplicate, duplicate))["a" to "b"])
    }
    @Test
    fun mapAccessibilityExplainsThatOnlyEdgesAreConfirmedRelationships() {
        val people = listOf(
            app.socialos.data.ContactIdentity("a", "Aarav", 1L, 1L),
            app.socialos.data.ContactIdentity("b", "Mira", 1L, 1L)
        )
        val description = relationshipMapAccessibilityDescription(people, listOf(link("a", "b")), "a")
        org.junit.Assert.assertTrue(description.contains("confirmed person-to-person connections"))
        org.junit.Assert.assertTrue("the honeycomb layout guides must be announced", description.contains("hexagonal rings are layout guides"))
        org.junit.Assert.assertTrue(description.contains("Aarav is selected"))
    }

    @Test
    fun confirmedConnectionCountExcludesDuplicatesMalformedAndMissingPeople() {
        val people = listOf(
            app.socialos.data.ContactIdentity("a", "Aarav", 1L, 1L),
            app.socialos.data.ContactIdentity("b", "Mira", 1L, 1L),
            app.socialos.data.ContactIdentity("c", "Kabir", 1L, 1L)
        )
        val links = listOf(
            link("a", "b"),
            link("b", "a"),
            link("b", "c"),
            link("a", "missing"),
            link("", "c"),
            link("c", "c")
        )

        assertEquals(2, relationshipMapConfirmedConnectionCount(people, links))
        assertEquals(1, relationshipMapMissingEndpointCount(people, links))
    }

    @Test
    fun missingEndpointCountDoesNotTreatMalformedOrDuplicateRowsAsMissingPeople() {
        val people = listOf(
            app.socialos.data.ContactIdentity("a", "Aarav", 1L, 1L),
            app.socialos.data.ContactIdentity("b", "Mira", 1L, 1L)
        )
        val links = listOf(link("a", "b"), link("b", "a"), link("", "unknown"), link("x", "x"))

        assertEquals(0, relationshipMapMissingEndpointCount(people, links))
    }

}
