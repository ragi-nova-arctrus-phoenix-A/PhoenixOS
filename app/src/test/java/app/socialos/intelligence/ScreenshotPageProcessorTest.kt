package app.socialos.intelligence

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ScreenshotPageProcessorTest {
    @Test fun optionalOcrPassFailureIsIgnoredSoPrimaryOcrCanBeRetained() {
        val latinResult = listOf("Latin OCR succeeded")

        val devanagariResult = ScreenshotPageProcessor.optionalPass<List<String>> {
            throw IllegalStateException("Optional recognizer model is unavailable.")
        }

        assertNull(devanagariResult)
        assertSame("Latin OCR succeeded", latinResult.single())
    }

    @Test fun optionalOcrPassDoesNotSwallowCancellation() {
        val cancellation = CancellationException("OCR import cancelled.")

        val thrown = runCatching {
            ScreenshotPageProcessor.optionalPass<String> { throw cancellation }
        }.exceptionOrNull()

        assertSame(cancellation, thrown)
    }
}
