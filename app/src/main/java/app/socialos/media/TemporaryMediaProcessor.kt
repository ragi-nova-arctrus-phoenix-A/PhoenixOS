package app.socialos.media

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

/**
 * Stages authorised media in the app cache for a bounded analysis operation.
 * The temporary copy is deleted on success, failure, timeout, or cancellation.
 * Callers must not persist the staged path or media bytes.
 */
object TemporaryMediaProcessor {
    const val DEFAULT_MAX_BYTES = 20L * 1024L * 1024L
    const val DEFAULT_TIMEOUT_MILLIS = 30_000L
    private const val BUFFER_SIZE = 8 * 1024
    private const val PREFIX = "phoenix-media-"
    private const val SUFFIX = ".tmp"

    suspend fun <T> stageAndProcess(
        input: InputStream,
        cacheDirectory: File,
        maxBytes: Long = DEFAULT_MAX_BYTES,
        timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
        analyzer: suspend (File) -> T
    ): T {
        require(maxBytes > 0) { "Media size limit must be positive." }
        require(timeoutMillis > 0) { "Media processing timeout must be positive." }
        cacheDirectory.mkdirs()
        val staged = File(cacheDirectory, "$PREFIX${UUID.randomUUID()}$SUFFIX")
        return try {
            withTimeout(timeoutMillis) {
                input.use { source ->
                    FileOutputStream(staged).use { output ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        try {
                            var total = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = source.read(buffer)
                                if (count < 0) break
                                require(count.toLong() <= maxBytes - total) {
                                    "Selected media exceeds the local analysis size limit."
                                }
                                total += count
                                output.write(buffer, 0, count)
                            }
                            output.fd.sync()
                        } finally {
                            // Do not leave the most recently read media bytes in a
                            // reusable heap buffer after the bounded staging operation.
                            buffer.fill(0)
                        }
                    }
                }
                analyzer(staged)
            }
        } finally {
            input.runCatching { close() }
            staged.delete()
        }
    }

    fun deleteAbandonedTemporaryFiles(cacheDirectory: File): Int {
        val candidates = cacheDirectory.listFiles()
            ?.filter { it.isFile && it.name.startsWith(PREFIX) && it.name.endsWith(SUFFIX) }
            .orEmpty()
        return candidates.count { it.delete() }
    }
}
