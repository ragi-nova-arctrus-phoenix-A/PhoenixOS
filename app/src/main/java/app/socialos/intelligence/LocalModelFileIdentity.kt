package app.socialos.intelligence

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * Lightweight identity for a model file already loaded by the native runtime.
 * A path, size, and timestamp alone can collide when a model is replaced in place.
 * SHA-256 samples five evenly distributed windows to catch many same-size/same-time
 * replacements without hashing a potentially multi-gigabyte model in full. Sampling
 * is a lightweight change detector, not a cryptographic proof of whole-file identity.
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
            val lastOffset = (length - sampleSize).coerceAtLeast(0L)
            val threeQuarterOffset = (lastOffset / 4L) * 3L + (lastOffset % 4L) * 3L / 4L
            // Five evenly distributed windows catch more in-place replacements
            // without hashing an entire multi-gigabyte model on each inference.
            val offsets = listOf(
                0L,
                lastOffset / 4L,
                lastOffset / 2L,
                threeQuarterOffset,
                lastOffset
            ).distinct()
            val sample = ByteArray(sampleSize)
            val digest = MessageDigest.getInstance("SHA-256")
            RandomAccessFile(file, "r").use { input ->
                offsets.forEach { offset ->
                    input.seek(offset)
                    input.readFully(sample)
                    digest.update(sample)
                }
            }
            return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        }
    }
}


/**
 * Revalidates the lightweight model snapshot after native loading. This is a
 * best-effort replacement detector; sampled fingerprints are not whole-file
 * integrity proofs.
 */
internal fun modelFileMatchesIdentity(file: File, expected: LocalModelFileIdentity): Boolean =
    runCatching { file.isFile && LocalModelFileIdentity.from(file) == expected }.getOrDefault(false)
