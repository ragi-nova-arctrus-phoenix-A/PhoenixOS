package app.socialos.connectors.meta

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

data class MetaExportZipThread(
    val entryPath: String,
    val json: String
)

/**
 * Extracts only Meta inbox thread JSON entries from a user-selected archive.
 * Entries are never written to disk; all paths are treated as labels, not filesystem paths.
 */
object MetaExportZipReader {
    const val MAX_ARCHIVE_BYTES = 50 * 1024 * 1024
    const val MAX_TOTAL_UNCOMPRESSED_BYTES = 150 * 1024 * 1024
    const val MAX_THREAD_FILES = 200
    private const val MAX_ENTRIES = 5_000
    private val threadPath = Regex("""(?:^|/)messages/inbox/.+/message_\\d+\\.json$""", RegexOption.IGNORE_CASE)

    fun extractThreads(archive: ByteArray): List<MetaExportZipThread> {
        require(archive.isNotEmpty()) { "The selected ZIP archive is empty." }
        require(archive.size <= MAX_ARCHIVE_BYTES) { "This ZIP archive exceeds the 50 MB import limit." }
        val threads = mutableListOf<MetaExportZipThread>()
        var totalUncompressed = 0L
        var entryCount = 0
        ZipInputStream(ByteArrayInputStream(archive)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                require(entryCount <= MAX_ENTRIES) { "This ZIP contains too many entries to inspect safely." }
                val selected = !entry.isDirectory && threadPath.containsMatchIn(entry.name)
                val output = if (selected) ByteArrayOutputStream() else null
                val buffer = ByteArray(8 * 1024)
                var entryBytes = 0
                while (true) {
                    val count = zip.read(buffer)
                    if (count < 0) break
                    totalUncompressed += count
                    entryBytes += count
                    require(totalUncompressed <= MAX_TOTAL_UNCOMPRESSED_BYTES) {
                        "The expanded ZIP contents exceed the 150 MB safety limit."
                    }
                    if (selected) {
                        require(entryBytes <= MetaMessageExportParser.MAX_JSON_CHARACTERS) {
                            "Thread file ${entry.name.substringAfterLast('/')} exceeds the 20 MB JSON limit."
                        }
                        output!!.write(buffer, 0, count)
                    }
                }
                if (selected) {
                    require(threads.size < MAX_THREAD_FILES) {
                        "This ZIP contains more than 200 inbox thread files. Import a smaller export."
                    }
                    threads += MetaExportZipThread(
                        entryPath = entry.name.take(500),
                        json = output!!.toString(Charsets.UTF_8.name())
                    )
                }
                zip.closeEntry()
            }
        }
        require(threads.isNotEmpty()) {
            "No supported messages/inbox thread JSON files were found in this ZIP."
        }
        return threads
    }
}
