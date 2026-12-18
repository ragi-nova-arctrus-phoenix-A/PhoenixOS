package app.socialos.intelligence

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Bounded GGUF header check; native llama.cpp still validates architecture and tensors. */
internal object GgufFileHeaderValidator {
    private const val HEADER_BYTES = 24
    private const val MAX_TENSOR_COUNT = 1_000_000L
    private const val MAX_METADATA_ENTRIES = 10_000L

    data class Header(
        val version: Int,
        val tensorCount: Long,
        val metadataEntryCount: Long
    )

    fun read(file: File): Header? {
        if (!file.isFile || file.length() < HEADER_BYTES) return null
        return runCatching {
            val bytes = ByteArray(HEADER_BYTES)
            RandomAccessFile(file, "r").use { input -> input.readFully(bytes) }
            if (bytes[0] != 0x47.toByte() ||
                bytes[1] != 0x47.toByte() ||
                bytes[2] != 0x55.toByte() ||
                bytes[3] != 0x46.toByte()
            ) return null

            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            buffer.position(4)
            val version = buffer.int
            val tensorCount = buffer.long
            val metadataCount = buffer.long
            if (version !in 1..3) return null
            if (tensorCount !in 1..MAX_TENSOR_COUNT) return null
            if (metadataCount !in 1..MAX_METADATA_ENTRIES) return null
            Header(version, tensorCount, metadataCount)
        }.getOrNull()
    }

    fun isSupportedHeader(file: File): Boolean = read(file) != null
}
