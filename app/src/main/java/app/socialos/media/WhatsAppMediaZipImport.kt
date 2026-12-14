package app.socialos.media

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/** Inspects a user-selected WhatsApp companion ZIP through a bounded temporary copy. */
object WhatsAppMediaZipImport {
    const val MAX_ARCHIVE_BYTES = 250L * 1024L * 1024L
    private const val TEMP_PREFIX = "phoenix-zip-import-"
    private const val TEMP_SUFFIX = ".tmp"

    fun inspect(context: Context, uri: Uri, requestedFileNames: Collection<String>): Map<String, MediaZipMatch> {
        require(requestedFileNames.isNotEmpty()) { "This text export contains no recognised media filenames." }
        val archive = File.createTempFile(TEMP_PREFIX, TEMP_SUFFIX, context.cacheDir)
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: error("PhoenixOS could not open the selected ZIP.")
            input.use { source ->
                FileOutputStream(archive).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        require(count.toLong() <= MAX_ARCHIVE_BYTES - total) {
                            "The selected ZIP is larger than the 250 MB inspection limit."
                        }
                        total += count
                        output.write(buffer, 0, count)
                    }
                    output.fd.sync()
                }
            }
            return WhatsAppMediaZipReader.inspect(archive, requestedFileNames)
        } finally {
            archive.delete()
        }
    }

    suspend fun <T> process(
        context: Context,
        uri: Uri,
        requestedFileName: String,
        cacheDirectory: File,
        analyzer: suspend (File) -> T
    ): T {
        require(requestedFileName.isNotBlank()) { "Attachment filename is missing." }
        cacheDirectory.mkdirs()
        val archive = File.createTempFile(TEMP_PREFIX, TEMP_SUFFIX, cacheDirectory)
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: error("PhoenixOS could not reopen the selected WhatsApp ZIP.")
            input.use { source ->
                FileOutputStream(archive).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        require(count.toLong() <= MAX_ARCHIVE_BYTES - total) {
                            "The selected ZIP is larger than the 250 MB processing limit."
                        }
                        total += count
                        output.write(buffer, 0, count)
                    }
                    output.fd.sync()
                }
            }
            val match = WhatsAppMediaZipReader.inspect(archive, listOf(requestedFileName))
                .getValue(requestedFileName)
            return WhatsAppMediaZipReader.process(archive, match, cacheDirectory, analyzer)
        } finally {
            archive.delete()
        }
    }

    fun deleteAbandonedTemporaryArchives(cacheDirectory: File): Int {
        var deleted = 0
        cacheDirectory.listFiles().orEmpty()
            .filter { it.isFile && it.name.startsWith(TEMP_PREFIX) && it.name.endsWith(TEMP_SUFFIX) }
            .forEach { if (it.delete()) deleted++ }
        return deleted
    }
}
