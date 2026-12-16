package app.socialos

import app.socialos.data.ContactIdentity
import app.socialos.data.RelationshipLink
import org.junit.Assert.assertEquals
import org.junit.Test

class ConfirmedRelationshipProfilesTest {
    private fun person(id: String, name: String) = ContactIdentity(
        contactId = id, displayName = name, createdAt = 1L, updatedAt = 1L
    )

    private fun link(a: String, b: String, label: String = "Friend") = RelationshipLink(
        personAId = a, personBId = b, relationshipLabel = label, note = "", createdAt = 1L
    )

    @Test
    fun profileTargetsIncludeOnlyKnownDirectConfirmedConnections() {
        val people = listOf(person("self", "Self"), person("a", "Aarav"), person("b", "Mira"))
        val links = listOf(link("self", "a"), link("b", "missing"), link("self", "missing"))
        assertEquals(listOf("Aarav"), confirmedRelationshipProfiles("self", people, links).map { it.first.displayName })
    }

    @Test
    fun duplicateLinksDoNotCreateDuplicateProfileDestinations() {
        val people = listOf(person("self", "Self"), person("a", "Aarav"))
        val targets = confirmedRelationshipProfiles("self", people, listOf(link("self", "a"), link("a", "self", "Colleague")))
        assertEquals(1, targets.size)
        assertEquals("Aarav", targets.single().first.displayName)
        assertEquals("Friend", targets.single().second.relationshipLabel)
    }

    @Test
    fun profileTargetsHandleRelationshipStoredInReverseDirection() {
        val people = listOf(person("self", "Self"), person("a", "Aarav"))
        val targets = confirmedRelationshipProfiles("self", people, listOf(link("a", "self", "Colleague")))
        assertEquals("Aarav", targets.single().first.displayName)
        assertEquals("Colleague", targets.single().second.relationshipLabel)
    }

    @Test
    fun backNavigationReturnsPreviousKnownProfileAndPopsOneEntry() {
        val people = listOf(person("a", "Aarav"), person("b", "Mira"))
        val (previous, remaining) = popProfileNavigationTarget(listOf("a", "b"), people)
        assertEquals("Mira", previous?.displayName)
        assertEquals(listOf("a"), remaining)
    }

    @Test
    fun backNavigationSafelySkipsDeletedProfileAndClearsItsEntry() {
        val people = listOf(person("a", "Aarav"))
        val (previous, remaining) = popProfileNavigationTarget(listOf("missing"), people)
        assertEquals(null, previous)
        assertEquals(emptyList<String>(), remaining)
    }

    @Test
    fun backNavigationSkipsDeletedEntriesToNearestKnownProfile() {
        val people = listOf(person("a", "Aarav"))
        val (previous, remaining) = popProfileNavigationTarget(listOf("a", "deleted"), people)
        assertEquals("Aarav", previous?.displayName)
        assertEquals(emptyList<String>(), remaining)
    }

    @Test
    fun emptyBackStackDoesNotChangeNavigationState() {
        val stack = emptyList<String>()
        val (previous, remaining) = popProfileNavigationTarget(stack, listOf(person("a", "Aarav")))
        assertEquals(null, previous)
        assertEquals(stack, remaining)
    }

    @Test
    fun profileNavigationHistoryIsBoundedToMostRecentEntries() {
        val pushed = pushProfileNavigationTarget((1..12).map { "id-$it" }, "current")
        assertEquals(12, pushed.size)
        assertEquals("id-2", pushed.first())
        assertEquals("current", pushed.last())
    }

    @Test
    fun profileNavigationDoesNotStoreBlankIdsOrAllowInvalidDepth() {
        val stack = listOf("existing")
        assertEquals(stack, pushProfileNavigationTarget(stack, " ", maxDepth = 12))
        assertEquals(emptyList<String>(), pushProfileNavigationTarget(stack, "next", maxDepth = 0))
    }

    @Test
    fun profileNavigationDoesNotAddDuplicateAdjacentEntries() {
        val stack = listOf("a", "b")
        assertEquals(stack, pushProfileNavigationTarget(stack, "b"))
    }

    @Test
    fun selfLinksDoNotCreateSelfNavigationTargets() {
        val people = listOf(person("self", "Self"))
        assertEquals(emptyList<String>(), confirmedRelationshipProfiles("self", people, listOf(link("self", "self"))).map { it.first.contactId })
    }

    @Test
    fun profileTargetsPreserveConfirmedRelationshipOrder() {
        val people = listOf(person("self", "Self"), person("a", "Aarav"), person("b", "Mira"))
        val targets = confirmedRelationshipProfiles("self", people, listOf(link("self", "b"), link("a", "self")))
        assertEquals(listOf("Mira", "Aarav"), targets.map { it.first.displayName })
    }

    @Test
    fun blankProfileIdCannotResolveMalformedBlankLinks() {
        val people = listOf(person(" ", "Invalid"), person("a", "Aarav"))
        val malformed = listOf(link("", " ", "Unknown"))
        assertEquals(emptyList<String>(), confirmedRelationshipProfiles("", people, malformed).map { it.first.contactId })
    }

    @Test
    fun unrelatedProfilesReturnNoNavigationTargets() {
        val people = listOf(person("self", "Self"), person("a", "Aarav"))
        assertEquals(emptyList<String>(), confirmedRelationshipProfiles("self", people, listOf(link("a", "unknown"))).map { it.first.displayName })
    }
}
