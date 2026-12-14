package app.socialos.security

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.NoSuchFileException
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest

/**
 * Fingerprint of the SQLite database and every recognised sidecar as one logical file set.
 *
 * The digest includes stable filenames, lengths and streamed file contents. It deliberately
 * does not include timestamps or absolute paths, so moving an intact set does not change its
 * identity. The observer must be used only while Room and every other database writer are
 * quiescent; the repeated observation is a race detector, not a substitute for that gate.
 */
internal data class DatabaseFileSetFingerprint(
    val sha256: String,
    val files: List<String>,
    val totalBytes: Long
) {
    init {
        require(sha256.matches(Regex("^[0-9a-f]{64}$")))
        require(files.isNotEmpty() && files.first() == MAIN_SUFFIX)
        require(totalBytes >= 0L)
    }
}

/**
 * Read-only observer for phoenixos.db and its SQLite sidecars.
 *
 * A null result means that the main database and all recognised sidecars were positively
 * observed absent. A sidecar without the main database is an inconsistent file set and fails
 * closed. Symlinks, directories, special files, read failures and mutation during observation
 * are rejected rather than converted into an "absent" fingerprint.
 */
internal class DatabaseFileSetFingerprintObserver(
    private val afterFirstPass: (() -> Unit)? = null
) {
    @Throws(IOException::class, IllegalStateException::class)
    fun observe(databaseFile: File): DatabaseFileSetFingerprint? {
        val main = databaseFile.absoluteFile.toPath().normalize()
        val parent = main.parent ?: throw IllegalArgumentException("Database path must have a parent directory.")
        val name = main.fileName?.toString()?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Database path must have a filename.")
        val paths = SIDECAR_SUFFIXES.map { suffix -> suffix to parent.resolve(name + suffix) }

        val firstPresence = paths.map { (suffix, path) -> suffix to existsNoFollow(path) }.toMap()
        if (firstPresence.values.none { it }) return null
        check(firstPresence.getValue(MAIN_SUFFIX)) {
            "SQLite sidecar files exist without the main database; refusing an incomplete file set."
        }

        val first = readPass(paths, firstPresence)
        afterFirstPass?.invoke()

        val secondPresence = paths.map { (suffix, path) -> suffix to existsNoFollow(path) }.toMap()
        check(firstPresence == secondPresence) {
            "SQLite database file set changed during fingerprint observation."
        }
        val second = readPass(paths, secondPresence)
        check(first.digest == second.digest && first.files == second.files &&
            first.totalBytes == second.totalBytes
        ) { "SQLite database contents changed during fingerprint observation." }

        return DatabaseFileSetFingerprint(
            sha256 = first.digest,
            files = first.files,
            totalBytes = first.totalBytes
        )
    }

    private fun readPass(
        paths: List<Pair<String, Path>>,
        expectedPresence: Map<String, Boolean>
    ): PassResult {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(DIGEST_VERSION)
        val names = mutableListOf<String>()
        var totalBytes = 0L

        paths.forEach { (suffix, path) ->
            if (!expectedPresence.getValue(suffix)) return@forEach
            val before = attributes(path)
            check(before.isRegularFile) { "Database artifact is not a regular file: $suffix" }
            check(!Files.isSymbolicLink(path)) { "Symbolic links are not accepted as database artifacts: $suffix" }

            val filename = path.fileName.toString().toByteArray(Charsets.UTF_8)
            updateLengthPrefixed(digest, filename.size.toLong())
            digest.update(filename)
            updateLengthPrefixed(digest, before.size())

            var bytesRead = 0L
            Files.newInputStream(path).use { input ->
                val buffer = ByteArray(STREAM_BUFFER_BYTES)
                try {
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        digest.update(buffer, 0, count)
                        bytesRead = Math.addExact(bytesRead, count.toLong())
                    }
                } finally {
                    buffer.fill(0)
                }
            }

            val after = attributes(path)
            check(before.stableEquals(after) && bytesRead == before.size()) {
                "Database artifact changed while it was being fingerprinted: $suffix"
            }
            totalBytes = Math.addExact(totalBytes, bytesRead)
            names += suffix
        }

        return PassResult(
            digest = digest.digest().toHex(),
            files = names,
            totalBytes = totalBytes
        )
    }

    private fun attributes(path: Path): BasicFileAttributes {
        check(!Files.isSymbolicLink(path)) { "Symbolic links are not accepted as database artifacts." }
        return try {
            Files.readAttributes(path, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
        } catch (missing: NoSuchFileException) {
            throw IllegalStateException("Database artifact disappeared during fingerprint observation.", missing)
        }
    }

    private fun existsNoFollow(path: Path): Boolean =
        try {
            Files.readAttributes(path, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
            true
        } catch (_: NoSuchFileException) {
            false
        }

    private fun updateLengthPrefixed(digest: MessageDigest, value: Long) {
        for (shift in 56 downTo 0 step 8) {
            digest.update((value ushr shift).toByte())
        }
    }

    private data class PassResult(
        val digest: String,
        val files: List<String>,
        val totalBytes: Long
    )

    private companion object {
        const val MAIN_SUFFIX = ""
        const val STREAM_BUFFER_BYTES = 32 * 1024
        val DIGEST_VERSION = "PhoenixOS-DB-FILESET-v1".toByteArray(Charsets.UTF_8)
        val SIDECAR_SUFFIXES = listOf("", "-wal", "-shm", "-journal")
    }
}

private fun BasicFileAttributes.stableEquals(other: BasicFileAttributes): Boolean =
    isRegularFile == other.isRegularFile &&
        size() == other.size() &&
        lastModifiedTime() == other.lastModifiedTime() &&
        creationTime() == other.creationTime() &&
        fileKey()?.toString() == other.fileKey()?.toString()

private fun ByteArray.toHex(): String =
    joinToString("") { byte -> "%02x".format(byte) }
