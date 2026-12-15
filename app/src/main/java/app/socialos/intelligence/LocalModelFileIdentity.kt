package app.socialos.intelligence

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * Lightweight identity for a model file already loaded by the native runtime.
 * A path, size, and timestamp alone can collide when a model is replaced in place.
 * SHA-256 samples from the beginning, middle, and end detect same-size/same-time
 * replacements without hashing a potentially multi-gigabyte model in full.
 */
internal data class LocalModelFileIdentity(
    val canonicalPath: String,
    val byteLength: Long,
    val lastModifiedMillis: Long,
    val sampledFingerprint: String
) {
    companion object {
        private const val SAMPLE_BYTES = 64 * 1024

        fun from(file: File): LocalModelFileIdentity {
            require(file.isFile) { "The local model file is unavailable." }
            val length = file.length()
            return LocalModelFileIdentity(
                canonicalPath = file.canonicalPath,
                byteLength = length,
                lastModifiedMillis = file.lastModified(),
                sampledFingerprint = fingerprint(file, length)
            )
        }

        private fun fingerprint(file: File, length: Long): String {
            val sampleSize = minOf(SAMPLE_BYTES.toLong(), length).toInt()
            val prefix = ByteArray(sampleSize)
            val middle = ByteArray(sampleSize)
            val suffix = ByteArray(sampleSize)
            RandomAccessFile(file, "r").use { input ->
                input.readFully(prefix)
                input.seek(((length - sampleSize) / 2L).coerceAtLeast(0L))
                input.readFully(middle)
                input.seek((length - sampleSize).coerceAtLeast(0L))
                input.readFully(suffix)
            }
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(prefix)
            digest.update(middle)
            digest.update(suffix)
            return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        }
    }
}
