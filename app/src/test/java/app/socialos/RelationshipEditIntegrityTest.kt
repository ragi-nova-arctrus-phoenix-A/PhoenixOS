package app.socialos

import app.socialos.data.RelationshipLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RelationshipEditIntegrityTest {
    private fun link(a: String, b: String, label: String = "Friend") = RelationshipLink(
        personAId = a,
        personBId = b,
        relationshipLabel = label,
        note = "",
        createdAt = 1L
    )

    @Test
    fun normalizesPairRegardlessOfSelectionOrder() {
        assertEquals("a" to "z", normalizedRelationshipPair("z", "a"))
        assertEquals("a" to "z", normalizedRelationshipPair("a", "z"))
    }

    @Test
    fun rejectsBlankAndSelfRelationshipPairs() {
        assertEquals(null, normalizedRelationshipPair("", "a"))
        assertEquals(null, normalizedRelationshipPair(" ", "a"))
        assertEquals(null, normalizedRelationshipPair("same", "same"))
    }

    @Test
    fun detectsDuplicateEvenWhenExistingPairUsesReverseOrder() {
        val links = listOf(link("z", "a"))
        assertTrue(hasRelationshipPairConflict(links, null, "a", "z"))
    }

    @Test
    fun editingOriginalReverseOrderedPairDoesNotConflictWithItself() {
        val original = link("z", "a")
        assertFalse(hasRelationshipPairConflict(listOf(original), original, "a", "z"))
    }

    @Test
    fun editingCannotSilentlyOverwriteAnotherExistingPair() {
        val original = link("z", "a", "Friend")
        val duplicate = link("a", "z", "Colleague")
        assertTrue(hasRelationshipPairConflict(listOf(original, duplicate), original, "z", "a"))
    }

    @Test
    fun unrelatedExistingPairsDoNotBlockAnEdit() {
        val original = link("z", "a")
        val unrelated = link("x", "y")
        assertFalse(hasRelationshipPairConflict(listOf(original, unrelated), original, "a", "z"))
    }
}
