package app.socialos.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Movie
import android.graphics.PorterDuff
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.android.gms.tasks.Tasks
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

data class LocalMediaAnalysis(
    val category: String,
    val description: String,
    val analyzerId: String,
    val transcript: String? = null
)

/** Offline analyser: still images are bounded to ~1MP; GIFs sample at most three times. */
object LocalMediaImageAnalyzer {
    private const val MAX_DECODED_PIXELS = 1_000_000L
    private const val MAX_LABELS = 5
    private const val MAX_GIF_FRAMES = 3
    private const val ANALYZER_ID = "mlkit-image-labeling-bundled-17.0.9"

    fun supportsVisualLabels(mimeType: String): Boolean =
        mimeType.lowercase() in setOf("image/jpeg", "image/png", "image/webp", "image/gif")

    /** Returns start, middle and final valid sample times without scanning every GIF frame. */
    fun sampledGifFrameTimes(durationMillis: Int): List<Int> {
        if (durationMillis <= 1) return listOf(0)
        return listOf(0, durationMillis / 2, durationMillis - 1)
            .distinct()
            .take(MAX_GIF_FRAMES)
    }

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
        return if (mimeType.equals("image/gif", ignoreCase = true)) analyseGif(file)
        else analyseStillImage(file)
    }

    private fun analyseStillImage(file: File): LocalMediaAnalysis {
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
        val scores = try {
            labelBitmap(bitmap)
        } finally {
            bitmap.recycle()
        }
        return result("Image labels", scores, ANALYZER_ID)
    }

    private fun analyseGif(file: File): LocalMediaAnalysis {
        val movie = Movie.decodeFile(file.absolutePath)
            ?: error("PhoenixOS could not decode this GIF.")
        val width = movie.width()
        val height = movie.height()
        require(width > 0 && height > 0) { "This GIF has invalid frame dimensions." }

        val scale = minOf(
            1.0,
            kotlin.math.sqrt(MAX_DECODED_PIXELS.toDouble() / (width.toLong() * height.toLong()))
        )
        val targetWidth = max(1, (width * scale).toInt())
        val targetHeight = max(1, (height * scale).toInt())
        val frameBitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.RGB_565)
        val canvas = Canvas(frameBitmap)
        val combined = linkedMapOf<String, Float>()
        val times = sampledGifFrameTimes(movie.duration())
        try {
            val labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
            try {
                times.forEach { time ->
                    movie.setTime(time)
                    canvas.drawColor(android.graphics.Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    canvas.save()
                    canvas.scale(targetWidth.toFloat() / width, targetHeight.toFloat() / height)
                    movie.draw(canvas, 0f, 0f)
                    canvas.restore()
                    val labels = Tasks.await(labeler.process(InputImage.fromBitmap(frameBitmap, 0)))
                    labels.forEach { label ->
                        val existing = combined[label.text]
                        if (existing == null || label.confidence > existing) {
                            combined[label.text] = label.confidence
                        }
                    }
                }
            } finally {
                labeler.close()
            }
        } finally {
            // The bitmap is owned by this operation even if ML Kit client creation fails.
            frameBitmap.recycle()
        }
        return result("GIF sampled-frame labels (${times.size} frames)", combined, "${ANALYZER_ID}-gif3")
    }

    private fun labelBitmap(bitmap: Bitmap): Map<String, Float> {
        val labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
        return try {
            Tasks.await(labeler.process(InputImage.fromBitmap(bitmap, 0)))
                .associate { it.text to it.confidence }
        } finally {
            labeler.close()
        }
    }

    private fun result(
        prefix: String,
        scores: Map<String, Float>,
        analyzerId: String
    ): LocalMediaAnalysis {
        val summary = scores.entries
            .sortedByDescending { it.value }
            .take(MAX_LABELS)
            .joinToString(", ") { "${it.key} (${(it.value * 100).roundToInt()}%)" }
        return LocalMediaAnalysis(
            category = "visual_labels",
            description = if (summary.isBlank()) "$prefix: no confident labels found." else "$prefix (on-device): $summary.",
            analyzerId = analyzerId
        )
    }
}
