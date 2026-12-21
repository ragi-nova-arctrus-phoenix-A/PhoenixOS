package app.socialos.media

import java.io.File

/**
 * Removes only PhoenixOS-owned temporary processing files, never user imports,
 * model files, databases, or unrelated app cache entries.
 */
object TemporaryMediaCacheCleanup {
    const val STALE_AFTER_MILLIS = 24L * 60L * 60L * 1000L
    private val ownedPrefixes = listOf("phoenix-media-", "phoenix-zip-import-")
    private const val TEMP_SUFFIX = ".tmp"

    fun ownedTemporaryBytes(cacheDirectory: File): Long = cacheDirectory.listFiles().orEmpty()
        .asSequence()
        .filter { file -> file.isFile && file.name.endsWith(TEMP_SUFFIX) && ownedPrefixes.any(file.name::startsWith) }
        .sumOf(File::length)

    /** Remove every PhoenixOS-owned temporary copy while preserving unrelated cache files. */
    fun deleteAllOwnedTemporaryFiles(cacheDirectory: File): Int {
        val ownedFiles = cacheDirectory.listFiles().orEmpty().filter { file ->
            file.isFile && file.name.endsWith(TEMP_SUFFIX) && ownedPrefixes.any(file.name::startsWith)
        }
        ownedFiles.forEach { file ->
            check(file.delete() || !file.exists()) {
                "PhoenixOS could not remove one of its temporary media files."
            }
        }
        return ownedFiles.size
    }

    fun deleteStaleTemporaryFiles(cacheDirectory: File, nowMillis: Long = System.currentTimeMillis()): Int {
        val cutoff = nowMillis - STALE_AFTER_MILLIS
        return cacheDirectory.listFiles().orEmpty()
            .filter { file ->
                file.isFile &&
                    file.name.endsWith(TEMP_SUFFIX) &&
                    ownedPrefixes.any { prefix -> file.name.startsWith(prefix) } &&
                    file.lastModified() <= cutoff
            }
            .count { it.delete() }
    }
}
