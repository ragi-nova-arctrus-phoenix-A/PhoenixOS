package app.socialos

import app.socialos.data.RelationshipSuggestion
import app.socialos.data.RelationshipSuggestionWithPeople
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeopleCardRelationshipSuggestionTest {
    private fun suggestion(id: String, a: String, b: String) = RelationshipSuggestionWithPeople(
        suggestion = RelationshipSuggestion(
            suggestionId = id,
            personAId = a,
            personBId = b,
            relationshipLabel = "Friend",
            rationale = "Evidence-backed possibility",
            status = "pending",
            createdAt = 1L,
            reviewedAt = null
        ),
        personAName = a,
        personBName = b,
        evidenceCount = 2
    )

    @Test fun showsOnlyPendingSuggestionsThatInvolveTheViewedPerson() {
        val rows = listOf(
            suggestion("one", "alex", "sam"),
            suggestion("two", "taylor", "alex"),
            suggestion("three", "sam", "taylor")
        )
        val result = pendingRelationshipSuggestionsForPerson("alex", rows)
        assertEquals(listOf("one", "two"), result.map { it.suggestion.suggestionId })
    }

    @Test fun blankPersonIdNeverShowsRelationshipSuggestions() {
        val rows = listOf(suggestion("one", "alex", "sam"))
        assertTrue(pendingRelationshipSuggestionsForPerson("", rows).isEmpty())
        assertTrue(pendingRelationshipSuggestionsForPerson("   ", rows).isEmpty())
    }

    @Test fun noSuggestionsForOtherPeopleProducesAnEmptyProfileSection() {
        val rows = listOf(suggestion("one", "alex", "sam"))
        assertTrue(pendingRelationshipSuggestionsForPerson("taylor", rows).isEmpty())
    }
}
