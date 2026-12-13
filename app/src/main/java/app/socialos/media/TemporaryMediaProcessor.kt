package app.socialos.media

import java.io.File
import java.io.InputStream
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.coroutineContext

/**
 * Bounded staging for formats whose local decoder requires a seekable file.
 *
 * The staged file lives only in app cache, is never indexed or persisted, and is
 * deleted in finally even when analysis fails or the coroutine is cancelled.
 * Prefer streaming decoders directly from the content URI when available.
 */
object TemporaryMediaProcessor {
    const val DEFAULT_MAX_BYTES: Long = 20L * 1024L * 1024L
    const val DEFAULT_TIMEOUT_MILLIS: Long = 30_000L
    private const val TEMP_PREFIX = "phoenix-media-"

    class MediaTooLargeException(maxBytes: Long) :
        IllegalArgumentException("Media exceeds the local processing limit of $maxBytes bytes")

    suspend fun <T> stageAndProcess(
        input: InputStream,
        cacheDirectory: File,
        maxBytes: Long = DEFAULT_MAX_BYTES,
        timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
        analyzer: suspend (File) -> T
    ): T = withContext(Dispatchers.IO) {
        require(maxBytes > 0) { "maxBytes must be positive" }
        require(timeoutMillis > 0) { "timeoutMillis must be positive" }
        if (!cacheDirectory.exists() && !cacheDirectory.mkdirs()) {
            input.close()
            throw IllegalStateException("Unable to create private media cache")
        }
        val staged = File.createTempFile(TEMP_PREFIX, ".tmp", cacheDirectory)
        try {
            withTimeout(timeoutMillis) {
                input.use { source ->
                    FileOutputStream(staged).use { target ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var total = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = source.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > maxBytes) throw MediaTooLargeException(maxBytes)
                            target.write(buffer, 0, count)
                        }
                        target.fd.sync()
                    }
                }
                coroutineContext.ensureActive()
                analyzer(staged)
            }
        } finally {
            runCatching { input.close() }
            if (staged.exists()) staged.delete()
        }
    }

    /** Remove only this processor's abandoned cache files at app startup. */
    fun deleteAbandonedTemporaryFiles(cacheDirectory: File): Int {
        val files = cacheDirectory.listFiles() ?: return 0
        var deleted = 0
        files.filter { it.isFile && it.name.startsWith(TEMP_PREFIX) && it.name.endsWith(".tmp") }
            .forEach { if (it.delete()) deleted++ }
        return deleted
    }
}
