package app.socialos.intelligence

import java.io.File

/**
 * Lightweight identity for a model file already loaded by the native runtime.
 * A path alone is insufficient because imports can atomically replace the file
 * while keeping the same destination name.
 */
internal data class LocalModelFileIdentity(
    val canonicalPath: String,
    val byteLength: Long,
    val lastModifiedMillis: Long
) {
    companion object {
        fun from(file: File): LocalModelFileIdentity {
            require(file.isFile) { "The local model file is unavailable." }
            return LocalModelFileIdentity(
                canonicalPath = file.canonicalPath,
                byteLength = file.length(),
                lastModifiedMillis = file.lastModified()
            )
        }
    }
}
