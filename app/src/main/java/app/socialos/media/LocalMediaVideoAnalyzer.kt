package app.socialos.media

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

data class LocalVideoAnalysis(
    val category: String,
    val description: String,
    val analyzerId: String,
    val durationMillis: Long,
    val sampledFrames: Int
)

/** CPU/on-device video labelling with bounded duration, frame count and decoded pixels. */
object LocalMediaVideoAnalyzer {
    private const val MAX_DURATION_MILLIS = 180_000L
    private const val MAX_DECODED_PIXELS = 1_000_000L
    private const val MAX_FRAMES = 3
    private const val MAX_LABELS = 5
    private const val ANALYZER_ID = "mlkit-video-frame-labeling-bundled-17.0.9-sampled3"

    fun supportsVideo(mimeType: String): Boolean =
        mimeType.substringBefore(';').trim().lowercase(java.util.Locale.ROOT) in
            setOf("video/mp4", "video/quicktime", "video/3gpp")

    fun supportsDuration(durationMillis: Long): Boolean =
        durationMillis in 1L..MAX_DURATION_MILLIS

    /** Selects start, middle and final timestamps; never walks every frame. */
    fun sampledVideoFrameTimes(durationMillis: Long): List<Long> {
        if (durationMillis <= 1L) return listOf(0L)
        return listOf(0L, durationMillis / 2L, durationMillis - 1L)
            .distinct()
            .take(MAX_FRAMES)
    }

    fun analyse(file: File, mimeType: String): LocalVideoAnalysis {
        require(supportsVideo(mimeType)) { "This video format is not supported by the local analyser." }
        require(file.isFile && file.length() in 1L..TemporaryMediaProcessor.DEFAULT_MAX_BYTES) {
            "Video file is missing or exceeds the local analysis size limit."
        }

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?: error("PhoenixOS could not read this video's duration.")
            require(supportsDuration(duration)) {
                "Local video analysis is limited to videos up to three minutes."
            }

            val sourceWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: error("PhoenixOS could not read this video's width.")
            val sourceHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: error("PhoenixOS could not read this video's height.")
            require(sourceWidth > 0 && sourceHeight > 0) { "This video has invalid frame dimensions." }
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val swapsDimensions = rotation % 180 != 0
            val orientedWidth = if (swapsDimensions) sourceHeight else sourceWidth
            val orientedHeight = if (swapsDimensions) sourceWidth else sourceHeight
            val sourcePixels = orientedWidth.toLong() * orientedHeight.toLong()
            val scale = minOf(1.0, kotlin.math.sqrt(MAX_DECODED_PIXELS.toDouble() / sourcePixels))
            val targetWidth = max(1, (orientedWidth * scale).toInt())
            val targetHeight = max(1, (orientedHeight * scale).toInt())

            val labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
            val combined = linkedMapOf<String, Float>()
            val times = sampledVideoFrameTimes(duration)
            try {
                times.forEach { timeMillis ->
                    val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(
                            timeMillis * 1_000L,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            targetWidth,
                            targetHeight
                        )
                    } else {
                        retriever.getFrameAtTime(
                            timeMillis * 1_000L,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                        )
                    } ?: error("PhoenixOS could not decode a representative video frame.")
                    val bounded = try {
                        if (decoded.width <= targetWidth && decoded.height <= targetHeight) decoded
                        else Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true)
                    } catch (failure: Throwable) {
                        // Scaling can fail (including native OOM); always release the decoded frame.
                        decoded.recycle()
                        throw failure
                    }
                    try {
                        val labels = Tasks.await(labeler.process(InputImage.fromBitmap(bounded, 0)))
                        labels.forEach { label ->
                            val old = combined[label.text]
                            if (old == null || label.confidence > old) combined[label.text] = label.confidence
                        }
                    } finally {
                        bounded.recycle()
                        if (bounded !== decoded && !decoded.isRecycled) decoded.recycle()
                    }
                }
            } finally {
                labeler.close()
            }

            val summary = combined.entries.sortedByDescending { it.value }.take(MAX_LABELS)
                .joinToString(", ") { "${it.key} (${(it.value * 100).roundToInt()}%)" }
            return LocalVideoAnalysis(
                category = "video_visual_labels",
                description = if (summary.isBlank()) "Video sampled at ${times.size} representative frames (on-device); no confident labels found."
                else "Video sampled at ${times.size} representative frames (on-device): $summary.",
                analyzerId = ANALYZER_ID,
                durationMillis = duration,
                sampledFrames = times.size
            )
        } finally {
            retriever.release()
        }
    }
}
