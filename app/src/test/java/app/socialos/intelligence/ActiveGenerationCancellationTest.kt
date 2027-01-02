package app.socialos.intelligence

import kotlinx.coroutines.Job
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveGenerationCancellationTest {
    @Test
    fun cancelsTheCurrentlyAttachedGenerationJob() {
        val cancellation = ActiveGenerationCancellation()
        val generation = Job()

        cancellation.attach(generation)
        cancellation.cancel()

        assertTrue(generation.isCancelled)
    }

    @Test
    fun clearingACompletedGenerationPreventsLaterCancellation() {
        val cancellation = ActiveGenerationCancellation()
        val generation = Job()

        cancellation.attach(generation)
        cancellation.clear(generation)
        cancellation.cancel()

        assertFalse(generation.isCancelled)
    }
}
