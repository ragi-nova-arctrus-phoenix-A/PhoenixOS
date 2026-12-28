package app.socialos.intelligence

import app.socialos.data.PersonInsight
import app.socialos.data.PersonInsightEvidence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LongitudinalPersonInsightPolicyTest {
    private fun insight(
        id: String,
        category: String,
        statement: String,
        origin: String = "observed"
    ) = PersonInsight(
        insightId = id,
        contactId = "contact-a",
        category = category,
        statement = statement,
        confidence = 0.75f,
        origin = origin,
        status = "active",
        createdAt = 10L,
        updatedAt = 20L,
        lastObservedAt = 20L
    )

    private fun draft(
        id: String,
        category: String,
        statement: String
    ) = LocalPersonInsightAnalyzer.Draft(
        insight = insight(id, category, statement),
        evidence = (1L..3L).map { messageId ->
            PersonInsightEvidence(id, messageId, "chat-a", messageId * 10L)
        }
    )

    @Test
    fun preferencePolarityChangeMapsToExistingClaimForReview() {
        val existing = insight(
            "confirmed-coffee",
            "Preference",
            "Prefers coffee in the morning",
            origin = "user_confirmed"
        )
        val candidate = draft(
            "new-observation",
            "Preference",
            "No longer prefers coffee in the morning"
        )

        val result = LongitudinalPersonInsightPolicy.reconcile(listOf(candidate), listOf(existing)).single()

        assertTrue(result.isLongitudinalUpdate)
        assertEquals("confirmed-coffee", result.draft.insight.insightId)
        assertTrue(result.draft.evidence.all { it.insightId == "confirmed-coffee" })
        assertEquals("No longer prefers coffee in the morning", result.draft.insight.statement)
        assertEquals("user_confirmed", existing.origin)
        assertEquals("Prefers coffee in the morning", existing.statement)
    }

    @Test
    fun contractionsStillDetectPreferencePolarityChanges() {
        val existing = insight("coffee", "Preference", "Prefers coffee")
        val candidate = draft("coffee-change", "Preference", "Doesn't prefer coffee anymore")

        val result = LongitudinalPersonInsightPolicy.reconcile(listOf(candidate), listOf(existing)).single()

        assertTrue(result.isLongitudinalUpdate)
        assertEquals("coffee", result.draft.insight.insightId)
    }

    @Test
    fun unrelatedPreferencesRemainSeparateClaims() {
        val existing = insight("coffee", "Preference", "Prefers coffee in the morning")
        val candidate = draft("tea", "Preference", "Prefers tea in the evening")

        val result = LongitudinalPersonInsightPolicy.reconcile(listOf(candidate), listOf(existing)).single()

        assertFalse(result.isLongitudinalUpdate)
        assertEquals("tea", result.draft.insight.insightId)
    }

    @Test
    fun differentTimeOfDayPreferencesRemainSeparateActiveFacts() {
        val existing = insight("morning-coffee", "Preference", "Prefers coffee in the morning")
        val candidate = draft("evening-coffee", "Preference", "Prefers coffee in the evening")

        val result = LongitudinalPersonInsightPolicy.reconcile(listOf(candidate), listOf(existing)).single()

        assertFalse(result.isLongitudinalUpdate)
        assertEquals("evening-coffee", result.draft.insight.insightId)
        assertEquals("Prefers coffee in the evening", result.draft.insight.statement)
    }

    @Test
    fun explicitTimeOfDayChangeMapsToPriorFactForReview() {
        val existing = insight("coffee-routine", "Preference", "Prefers coffee in the morning")
        val candidate = draft("new-evening-routine", "Preference", "Now prefers coffee in the evening")

        val result = LongitudinalPersonInsightPolicy.reconcile(listOf(candidate), listOf(existing)).single()

        assertTrue(result.isLongitudinalUpdate)
        assertEquals("coffee-routine", result.draft.insight.insightId)
    }

    @Test
    fun cancelledOrPostponedPlanMapsToExistingPlanForReview() {
        val existing = insight("delhi-plan", "Plan or commitment", "Plans to visit Delhi next month")
        val candidate = draft("delhi-update", "Plan or commitment", "Delhi visit postponed")

        val result = LongitudinalPersonInsightPolicy.reconcile(listOf(candidate), listOf(existing)).single()

        assertTrue(result.isLongitudinalUpdate)
        assertEquals("delhi-plan", result.draft.insight.insightId)
    }

    @Test
    fun sameStatementDoesNotCreateLongitudinalUpdate() {
        val existing = insight("coffee", "Preference", "Prefers coffee")
        val candidate = draft("other-id", "Preference", "Prefers coffee")

        val result = LongitudinalPersonInsightPolicy.reconcile(listOf(candidate), listOf(existing)).single()

        assertFalse(result.isLongitudinalUpdate)
    }

    @Test
    fun recurringTopicsAreNotTreatedAsPreferenceOrPlanChanges() {
        val existing = insight("topic", "Recurring topic", "Discusses travel frequently")
        val candidate = draft("topic-new", "Recurring topic", "No longer discusses travel")

        val result = LongitudinalPersonInsightPolicy.reconcile(listOf(candidate), listOf(existing)).single()

        assertFalse(result.isLongitudinalUpdate)
    }
    @Test
    fun sameLegacyClaimReusesItsIdentityAcrossModelPages() {
        val legacy = insight("legacy-preference", "Preference", "Prefers coffee in the morning")
        val candidate = draft("new-fact-fingerprint", "Preference", "Prefers coffee in the morning")

        val result = LongitudinalPersonInsightPolicy.reconcile(listOf(candidate), listOf(legacy)).single()

        assertFalse(result.isLongitudinalUpdate)
        assertEquals("legacy-preference", result.draft.insight.insightId)
        assertTrue(result.draft.evidence.all { it.insightId == "legacy-preference" })
    }

    @Test
    fun strongParaphraseReusesExistingFactInsteadOfCreatingDuplicate() {
        val existing = insight("coffee", "Preference", "Enjoys coffee drinks")
        val candidate = draft("coffee-new-id", "Preference", "Likes coffee drinks")

        val result = LongitudinalPersonInsightPolicy.reconcile(listOf(candidate), listOf(existing)).single()

        assertFalse(result.isLongitudinalUpdate)
        assertEquals("coffee", result.draft.insight.insightId)
    }

    @Test
    fun strongParaphraseKeepsExistingCanonicalStatement() {
        val existing = insight("coffee", "Preference", "Enjoys coffee drinks")
        val candidate = draft("coffee-new-id", "Preference", "Likes coffee drinks")

        val result = LongitudinalPersonInsightPolicy.reconcile(listOf(candidate), listOf(existing)).single()

        assertFalse(result.isLongitudinalUpdate)
        assertEquals("Enjoys coffee drinks", result.draft.insight.statement)
        assertEquals("coffee", result.draft.insight.insightId)
    }

    @Test
    fun dismissedExactClaimDoesNotReappearWithANewIdentity() {
        val dismissed = insight("dismissed-coffee", "Preference", "Prefers coffee in the morning").copy(status = "dismissed")
        val candidate = draft("new-generated-id", "Preference", "Prefers coffee in the morning")

        val result = LongitudinalPersonInsightPolicy.reconcile(listOf(candidate), listOf(dismissed)).single()

        assertFalse(result.isLongitudinalUpdate)
        assertEquals("dismissed-coffee", result.draft.insight.insightId)
    }

    @Test
    fun dismissedDifferentPreferenceIsNotUsedToSuppressANewClaim() {
        val dismissed = insight("dismissed-coffee", "Preference", "Prefers coffee in the morning").copy(status = "dismissed")
        val candidate = draft("new-evening-preference", "Preference", "Prefers coffee in the evening")

        val result = LongitudinalPersonInsightPolicy.reconcile(listOf(candidate), listOf(dismissed)).single()

        assertFalse(result.isLongitudinalUpdate)
        assertEquals("new-evening-preference", result.draft.insight.insightId)
    }

}
