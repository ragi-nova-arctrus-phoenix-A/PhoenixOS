package app.socialos

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CancellableResultTest {
    @Test
    fun returnsSuccessfulValues() = runBlocking {
        val result = runCatchingCancellable { "complete" }
        assertTrue(result.isSuccess)
        assertEquals("complete", result.getOrNull())
    }

    @Test
    fun capturesOrdinaryFailures() = runBlocking {
        val result = runCatchingCancellable<String> { error("ordinary failure") }
        assertTrue(result.isFailure)
        assertEquals("ordinary failure", result.exceptionOrNull()?.message)
    }

    @Test
    fun rethrowsCancellationInsteadOfWrappingItInResult() = runBlocking {
        val cancellation = CancellationException("cancelled by parent")
        val thrown = try {
            runCatchingCancellable<String> { throw cancellation }
            null
        } catch (error: CancellationException) {
            error
        }
        assertSame(cancellation, thrown)
    }
}
