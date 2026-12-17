package app.socialos.media

import java.io.File
import java.text.Normalizer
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
            val allSafeEntries = mutableListOf<ZipEntry>()
            val acceptedEntries = mutableListOf<ZipEntry>()
            val rejectedEntryNames = mutableMapOf<String, String>()
            val enumeration = zip.entries()
            var expandedTotal = 0L
            var inspectedCount = 0
            while (enumeration.hasMoreElements()) {
                val entry = enumeration.nextElement()
                if (entry.isDirectory) continue
                inspectedCount++
                require(inspectedCount <= maxEntries) { "ZIP contains too many files to inspect safely." }
                val size = entry.size
                if (size < 0) {
                    if (isSafeEntryPath(entry.name)) {
                        allSafeEntries += entry
                        rejectedEntryNames[entry.name] = "ZIP entry has an unknown expanded size."
                    }
                    continue
                }
                // Account for every file, including unsafe paths that will never be opened.
                // Subtraction avoids Long overflow when processing hostile ZIP metadata.
                require(size <= maxTotalExpandedBytes - expandedTotal) {
                    "ZIP expands beyond the safe inspection limit."
                }
                expandedTotal += size
                if (!isSafeEntryPath(entry.name)) continue
                allSafeEntries += entry
                val compressed = entry.compressedSize
                val excessiveRatio = size > 0 &&
                    (compressed <= 0 || size.toDouble() / compressed.toDouble() > MAX_COMPRESSION_RATIO.toDouble())
                when {
                    size > maxEntryBytes -> rejectedEntryNames[entry.name] = "File exceeds the media processing limit."
                    excessiveRatio -> rejectedEntryNames[entry.name] = "File compression ratio exceeds the safety limit."
                    else -> acceptedEntries += entry
                }
            }

            val allByName = allSafeEntries.groupBy { normaliseName(it.name.substringAfterLast('/')) }
            val acceptedByName = acceptedEntries.groupBy { normaliseName(it.name.substringAfterLast('/')) }
            return targets.mapValues { (_, target) ->
                val matches = allByName[target].orEmpty()
                when {
                    matches.size > 1 -> MediaZipMatch.Ambiguous
                    matches.isEmpty() -> MediaZipMatch.Missing
                    matches.single().name in rejectedEntryNames ->
                        MediaZipMatch.Rejected(rejectedEntryNames.getValue(matches.single().name))
                    acceptedByName[target].orEmpty().size == 1 ->
                        MediaZipMatch.Available(acceptedByName.getValue(target).single().name, acceptedByName.getValue(target).single().size)
                    else -> MediaZipMatch.Rejected("File could not be safely validated.")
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
            val compressedSize = entry.compressedSize
            val excessiveRatio = entry.size > 0 &&
                (compressedSize <= 0 || entry.size.toDouble() / compressedSize.toDouble() > MAX_COMPRESSION_RATIO.toDouble())
            require(
                entry.size == available.sizeBytes &&
                    entry.size in 0..DEFAULT_MAX_ENTRY_BYTES &&
                    !excessiveRatio
            ) {
                "The selected ZIP entry changed or exceeds the media safety limits."
            }
            return TemporaryMediaProcessor.stageAndProcess(
                input = zip.getInputStream(entry),
                cacheDirectory = cacheDirectory,
                maxBytes = DEFAULT_MAX_ENTRY_BYTES
            ) { staged -> analyzer(staged) }
        }
    }

    private fun normaliseName(value: String): String =
        Normalizer.normalize(value.replace('\\\\', '/').substringAfterLast('/'), Normalizer.Form.NFKC)
            .trim()
            .lowercase(Locale.ROOT)

    private fun isSafeEntryPath(path: String): Boolean {
        if (path.isBlank() || path.startsWith('/') || path.startsWith('\\')) return false
        if (Regex("^[A-Za-z]:").containsMatchIn(path)) return false
        val segments = path.replace('\\', '/').split('/')
        return segments.none { it == ".." || it.isBlank() }
    }
}
