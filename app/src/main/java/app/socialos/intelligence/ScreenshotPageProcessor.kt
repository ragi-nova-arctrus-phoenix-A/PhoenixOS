package app.socialos.intelligence

import android.content.Context
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.Locale

data class ScreenshotPageExtraction(
    val text: String,
    val parse: ScreenshotChatParseResult,
    val stitched: ScreenshotSequenceResult
)

/** Runs OCR locally, strictly in the page order supplied by the user. */
object ScreenshotPageProcessor {
    /** Returns null for an optional-pass failure but never swallows coroutine cancellation. */
    internal fun <T> optionalPass(block: () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    suspend fun extract(context: Context, orderedUris: List<Uri>): ScreenshotPageExtraction =
        withContext(Dispatchers.IO) {
            require(orderedUris.isNotEmpty()) { "Choose at least one screenshot page." }
            val coroutineContext = currentCoroutineContext()
            val pageResults = orderedUris.map { uri ->
                coroutineContext.ensureActive()
                val image = InputImage.fromFilePath(context, uri)
                val latinRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                try {
                    try {
                        val latin = Tasks.await(latinRecognizer.process(image))
                        coroutineContext.ensureActive()
                        // The Devanagari pass is optional: even recognizer construction can
                        // fail on a device missing its bundled model, so isolate the entire
                        // optional lifecycle and retain the successful Latin OCR result.
                        val devanagari = optionalPass {
                            val recognizer = TextRecognition.getClient(
                                DevanagariTextRecognizerOptions.Builder().build()
                            )
                            try {
                                Tasks.await(recognizer.process(image))
                            } finally {
                                recognizer.close()
                            }
                        }
                        coroutineContext.ensureActive()
                        val lines = (
                            latin.textBlocks.flatMap { it.lines } +
                                (devanagari?.textBlocks?.flatMap { it.lines } ?: emptyList())
                            )
                        .mapNotNull { line ->
                            val bounds = line.boundingBox ?: return@mapNotNull null
                            ScreenshotOcrLine(
                                line.text,
                                bounds.left,
                                bounds.top,
                                bounds.right,
                                bounds.bottom
                            )
                        }
                        .distinctBy { "${it.text.trim().lowercase(Locale.ROOT)}|${it.top / 4}|${it.left / 4}" }
                        .sortedWith(compareBy<ScreenshotOcrLine> { it.top }.thenBy { it.left })
                        val text = lines.joinToString("\n") { it.text }
                        Triple(text, ScreenshotChatParser.parse(lines, image.width, image.height), uri)
                    } finally {
                        latinRecognizer.close()
                    }
            }

            val stitched = ScreenshotChatSequenceStitcher.stitch(
                pageResults.map { page ->
                    page.second.messages.map { ScreenshotReviewedMessage(it.text, it.side) }
                }
            )
            val combinedText = pageResults.joinToString("\n\n") { it.first }
            val firstParse = pageResults.first().second
            val incoming = stitched.messages.count { it.side == ScreenshotMessageSide.INCOMING }
            val outgoing = stitched.messages.count { it.side == ScreenshotMessageSide.OUTGOING }
            val uncertain = stitched.messages.size - incoming - outgoing
            val combinedParse = firstParse.copy(
                isLikelyChat = stitched.messages.size >= 3 &&
                    (incoming > 0 && outgoing > 0 || firstParse.headerCandidate != null),
                messages = stitched.messages.mapIndexed { index, message ->
                    ScreenshotMessageCandidate(
                        text = message.text,
                        side = message.side,
                        top = index,
                        bottom = index + 1,
                        confidence = if (message.side == ScreenshotMessageSide.UNCERTAIN) 0.35f else 0.6f
                    )
                },
                incomingCount = incoming,
                outgoingCount = outgoing,
                uncertainCount = uncertain,
                confidence = if (stitched.messages.size >= 3 && incoming > 0 && outgoing > 0) 0.72f else 0.4f,
                warnings = (firstParse.warnings + stitched.warnings).distinct()
            )
            ScreenshotPageExtraction(combinedText, combinedParse, stitched)
        }
}
