package app.socialos.intelligence

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * Lightweight identity for a model file already loaded by the native runtime.
 * A path, size, and timestamp alone can collide when a model is replaced in place.
 * SHA-256 samples five evenly distributed windows twice and verifies file
 * metadata before and after sampling. This rejects snapshots that appear to have
 * changed during fingerprinting without hashing a potentially multi-gigabyte model
 * in full. Sampling remains a lightweight change detector, not a whole-file proof.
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
            val canonicalPath = file.canonicalPath
            val length = file.length()
            val lastModifiedMillis = file.lastModified()

            // Read the bounded sample twice. If the file is being replaced or
            // modified during fingerprinting, do not publish a mixed snapshot.
            val firstFingerprint = fingerprint(file, length)
            val secondFingerprint = fingerprint(file, length)
            require(
                file.isFile &&
                    file.canonicalPath == canonicalPath &&
                    file.length() == length &&
                    file.lastModified() == lastModifiedMillis &&
                    firstFingerprint == secondFingerprint
            ) {
                "The local model file changed while its identity was being checked."
            }

            return LocalModelFileIdentity(
                canonicalPath = canonicalPath,
                byteLength = length,
                lastModifiedMillis = lastModifiedMillis,
                sampledFingerprint = firstFingerprint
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
    try {
        file.isFile && LocalModelFileIdentity.from(file) == expected
    } catch (_: Exception) {
        // File replacement, access denial and I/O errors invalidate the snapshot.
        // Do not catch fatal VM errors such as OutOfMemoryError.
        false
    }
