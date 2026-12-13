package app.socialos.media

import java.io.File
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

sealed interface MediaZipMatch {
    data class Available(val entryName: String, val sizeBytes: Long) : MediaZipMatch
    data object Missing : MediaZipMatch
    data object Ambiguous : MediaZipMatch
    data class Rejected(val reason: String) : MediaZipMatch
}

/**
 * Looks up media referenced by a WhatsApp text export inside its companion ZIP.
 * Entries are streamed directly from ZipFile into bounded temporary staging; ZIP
 * paths are never extracted to disk and originals are never retained.
 */
object WhatsAppMediaZipReader {
    const val DEFAULT_MAX_ENTRIES = 5_000
    const val DEFAULT_MAX_TOTAL_EXPANDED_BYTES = 200L * 1024L * 1024L
    const val DEFAULT_MAX_ENTRY_BYTES = 20L * 1024L * 1024L
    private const val MAX_COMPRESSION_RATIO = 200L

    fun inspect(
        archive: File,
        requestedFileNames: Collection<String>,
        maxEntries: Int = DEFAULT_MAX_ENTRIES,
        maxTotalExpandedBytes: Long = DEFAULT_MAX_TOTAL_EXPANDED_BYTES,
        maxEntryBytes: Long = DEFAULT_MAX_ENTRY_BYTES
    ): Map<String, MediaZipMatch> {
        require(archive.isFile) { "Choose a WhatsApp ZIP export." }
        require(maxEntries > 0 && maxTotalExpandedBytes > 0 && maxEntryBytes > 0)
        val requested = requestedFileNames.distinct()
        val targets = requested.associateWith { normaliseName(it) }
        require(targets.values.none { it.isBlank() }) { "Attachment filename is empty." }

        ZipFile(archive).use { zip ->
            val entries = mutableListOf<ZipEntry>()
            val enumeration = zip.entries()
            var expandedTotal = 0L
            while (enumeration.hasMoreElements()) {
                val entry = enumeration.nextElement()
                if (entry.isDirectory) continue
                require(entries.size < maxEntries) { "ZIP contains too many files to inspect safely." }
                if (!isSafeEntryPath(entry.name)) continue
                val size = entry.size
                require(size >= 0) { "ZIP contains an entry with unknown expanded size." }
                require(size <= maxEntryBytes) { "ZIP contains a file larger than the media processing limit." }
                expandedTotal += size
                require(expandedTotal <= maxTotalExpandedBytes) { "ZIP expands beyond the safe inspection limit." }
                val compressed = entry.compressedSize
                if (size > 0 && (compressed <= 0 || size / compressed.coerceAtLeast(1) > MAX_COMPRESSION_RATIO)) {
                    continue
                }
                entries += entry
            }

            val byName = entries.groupBy { normaliseName(it.name.substringAfterLast('/')) }
            return targets.mapValues { (_, target) ->
                val matches = byName[target].orEmpty()
                when {
                    matches.isEmpty() -> MediaZipMatch.Missing
                    matches.size > 1 -> MediaZipMatch.Ambiguous
                    matches.single().size > maxEntryBytes -> MediaZipMatch.Rejected("File exceeds the media processing limit.")
                    else -> MediaZipMatch.Available(matches.single().name, matches.single().size)
                }
            }
        }
    }

    suspend fun <T> process(
        archive: File,
        match: MediaZipMatch,
        cacheDirectory: File,
        analyzer: suspend (File) -> T
    ): T {
        val available = match as? MediaZipMatch.Available
            ?: error("Only a uniquely matched, validated ZIP entry can be processed.")
        ZipFile(archive).use { zip ->
            val entry = zip.getEntry(available.entryName)
                ?: error("The selected attachment is no longer present in the ZIP.")
            require(!entry.isDirectory && isSafeEntryPath(entry.name)) {
                "The selected ZIP entry is not a safe file."
            }
            require(entry.size == available.sizeBytes && entry.size <= DEFAULT_MAX_ENTRY_BYTES) {
                "The selected ZIP entry changed or exceeds the media limit."
            }
            return TemporaryMediaProcessor.stageAndProcess(
                input = zip.getInputStream(entry),
                cacheDirectory = cacheDirectory,
                maxBytes = DEFAULT_MAX_ENTRY_BYTES
            ) { staged -> analyzer(staged) }
        }
    }

    private fun normaliseName(value: String): String =
        value.substringAfterLast('/').trim().lowercase(Locale.ROOT)

    private fun isSafeEntryPath(path: String): Boolean {
        if (path.isBlank() || path.startsWith('/') || path.startsWith('\\')) return false
        if (Regex("^[A-Za-z]:").containsMatchIn(path)) return false
        val segments = path.replace('\\', '/').split('/')
        return segments.none { it == ".." || it.isBlank() }
    }
}
