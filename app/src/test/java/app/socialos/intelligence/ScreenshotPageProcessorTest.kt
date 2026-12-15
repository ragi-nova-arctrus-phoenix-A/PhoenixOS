package app.socialos.intelligence

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ScreenshotPageProcessorTest {
    @Test fun optionalOcrPassFailureIsIgnoredSoPrimaryOcrCanBeRetained() {
        val latinResult = listOf("Latin OCR succeeded")
        val devanagariResult = ScreenshotPageProcessor.optionalPass<List<String>> {
            throw IllegalStateException("Optional recognizer model is unavailable.")
        }

        val combined = latinResult + (devanagariResult ?: emptyList())

        assertNull(devanagariResult)
        assertEquals(latinResult, combined)
    }

    @Test fun optionalOcrPassDoesNotSwallowCancellation() {
        val cancellation = CancellationException("OCR import cancelled.")

        val thrown = runCatching {
            ScreenshotPageProcessor.optionalPass<String> { throw cancellation }
        }.exceptionOrNull()

        assertSame(cancellation, thrown)
    }
    @Test fun optionalOcrPassReturnsSuccessfulResult() {
        val result = ScreenshotPageProcessor.optionalPass { "Devanagari OCR succeeded" }

        assertEquals("Devanagari OCR succeeded", result)
    }

}
