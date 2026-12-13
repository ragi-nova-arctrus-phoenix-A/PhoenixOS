package app.socialos.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.android.gms.tasks.Tasks
import java.io.File
import kotlin.math.roundToInt

data class LocalMediaAnalysis(
    val category: String,
    val description: String,
    val analyzerId: String
)

/**
 * Offline first-pass media analyser. Images are decoded to at most about one
 * megapixel before labelling to bound bitmap memory. GIF support deliberately
 * labels only the first decoded frame; it does not claim full animation analysis.
 */
object LocalMediaImageAnalyzer {
    private const val MAX_DECODED_PIXELS = 1_000_000L
    private const val MAX_LABELS = 5
    private const val ANALYZER_ID = "mlkit-image-labeling-bundled-17.0.9"

    fun supportsVisualLabels(mimeType: String): Boolean =
        mimeType.lowercase() in setOf("image/jpeg", "image/png", "image/webp", "image/gif")

    fun analyse(file: File, mimeType: String): LocalMediaAnalysis {
        if (!supportsVisualLabels(mimeType)) {
            return LocalMediaAnalysis(
                category = "media_metadata",
                description = "File type $mimeType is linked to its original message. Content was not analysed; a dedicated offline analyser is not available yet.",
                analyzerId = "metadata-only"
            )
        }
        require(file.isFile && file.length() in 1L..TemporaryMediaProcessor.DEFAULT_MAX_BYTES) {
            "Image file is missing or exceeds the local analysis limit."
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "This image could not be decoded." }

        var sample = 1
        while ((bounds.outWidth.toLong() / sample) * (bounds.outHeight.toLong() / sample) > MAX_DECODED_PIXELS) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, options)
            ?: error("PhoenixOS could not decode this image.")
        try {
            val labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
            val labels = try {
                Tasks.await(labeler.process(InputImage.fromBitmap(bitmap, 0)))
            } finally {
                labeler.close()
            }
            val summary = labels
                .sortedByDescending { it.confidence }
                .take(MAX_LABELS)
                .joinToString(", ") { "${it.text} (${(it.confidence * 100).roundToInt()}%)" }
            val frameNote = if (mimeType.equals("image/gif", ignoreCase = true)) "First GIF frame labels" else "Image labels"
            return LocalMediaAnalysis(
                category = "visual_labels",
                description = if (summary.isBlank()) "$frameNote: no confident labels found." else "$frameNote (on-device): $summary.",
                analyzerId = ANALYZER_ID
            )
        } finally {
            bitmap.recycle()
        }
    }
}
