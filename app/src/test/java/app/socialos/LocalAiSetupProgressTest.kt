package app.socialos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAiSetupProgressTest {
    @Test
    fun emptyWorkspaceShowsAllThreeSetupStepsAsPending() {
        val progress = localAiSetupProgress(
            conversationCount = 0,
            peopleCount = 0,
            modelReady = false
        )

        assertEquals(0, progress.completedSteps)
        assertEquals(3, progress.totalSteps)
        assertFalse(progress.isComplete)
        assertFalse(progress.conversationsImported)
        assertFalse(progress.peopleLinked)
        assertFalse(progress.localModelReady)
    }

    @Test
    fun setupProgressCountsEachCompletedStepIndependently() {
        val progress = localAiSetupProgress(
            conversationCount = 4,
            peopleCount = 0,
            modelReady = true
        )

        assertEquals(2, progress.completedSteps)
        assertTrue(progress.conversationsImported)
        assertFalse(progress.peopleLinked)
        assertTrue(progress.localModelReady)
        assertFalse(progress.isComplete)
    }

    @Test
    fun setupIsCompleteOnlyWhenHistoryPeopleAndModelAreReady() {
        val progress = localAiSetupProgress(
            conversationCount = 1,
            peopleCount = 2,
            modelReady = true
        )

        assertEquals(3, progress.completedSteps)
        assertTrue(progress.isComplete)
    }

    @Test
    fun emptyOrNegativeCountsDoNotMarkDataStepsComplete() {
        val progress = localAiSetupProgress(
            conversationCount = -1,
            peopleCount = 0,
            modelReady = false
        )

        assertEquals(0, progress.completedSteps)
    }
}
