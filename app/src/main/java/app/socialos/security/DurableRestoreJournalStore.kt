package app.socialos.security

import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException

/**
 * Crash-safe persistence for a single in-flight restore journal.
 *
 * The caller must place [journalFile] in app-private storage on the same filesystem as the
 * restore transaction. AtomicFile protects replacement of the journal itself; it does not
 * make database/key file operations transactional. Those remain the coordinator's job.
 */
internal class DurableRestoreJournalStore(journalFile: File) {
    private val baseFile = journalFile.canonicalFile
    private val atomicFile = AtomicFile(baseFile)

    @Synchronized
    fun read(): RestoreJournal? {
        val backupFile = File(baseFile.path + ".bak")
        if (!baseFile.exists() && !backupFile.exists()) return null

        val encoded = try {
            atomicFile.openRead().use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = input.read(chunk)
                    if (count < 0) break
                    require(buffer.size() + count <= MAX_JOURNAL_BYTES) {
                        "Restore journal exceeds the maximum supported size."
                    }
                    buffer.write(chunk, 0, count)
                }
                buffer.toByteArray()
            }
        } catch (error: FileNotFoundException) {
            if (!baseFile.exists() && !backupFile.exists()) return null
            throw IllegalStateException("Restore journal exists but could not be opened.", error)
        }

        return try {
            RestoreJournalCodec.decode(encoded)
        } finally {
            encoded.fill(0)
        }
    }

    @Synchronized
    fun write(journal: RestoreJournal) {
        val encoded = RestoreJournalCodec.encode(journal)
        var stream: java.io.FileOutputStream? = null
        try {
            stream = atomicFile.startWrite()
            stream.write(encoded)
            stream.flush()
            stream.fd.sync()
            atomicFile.finishWrite(stream)
            stream = null
        } catch (error: Throwable) {
            stream?.let { atomicFile.failWrite(it) }
            throw error
        } finally {
            encoded.fill(0)
        }
    }

    /**
     * Deletes only the journal record. A transaction coordinator may call this only after it
     * has independently verified a terminal state and safely retired all related artifacts.
     */
    @Synchronized
    fun delete() {
        atomicFile.delete()
    }

    private companion object {
        const val MAX_JOURNAL_BYTES = 4 * 1024
    }
}
