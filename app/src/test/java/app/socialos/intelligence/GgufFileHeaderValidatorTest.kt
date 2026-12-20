package app.socialos.intelligence

import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class GgufFileHeaderValidatorTest {
    @Test
    fun readsSupportedLittleEndianHeaderWithoutReadingTensorPayload() {
        val file = File.createTempFile("phoenix-header-", ".gguf")
        try {
            writeHeader(file, version = 3, tensors = 24L, metadata = 48L)
            val header = GgufFileHeaderValidator.read(file)
            assertNotNull(header)
            assertEquals(3, header?.version)
            assertEquals(24L, header?.tensorCount)
            assertEquals(48L, header?.metadataEntryCount)
        } finally {
            file.delete()
        }
    }

    @Test
    fun rejectsInvalidMagicVersionAndUnboundedCounts() {
        val file = File.createTempFile("phoenix-header-", ".gguf")
        try {
            writeHeader(file, version = 3, tensors = 1L, metadata = 1L, magic = byteArrayOf(1, 2, 3, 4))
            assertFalse(GgufFileHeaderValidator.isSupportedHeader(file))
            writeHeader(file, version = 99, tensors = 1L, metadata = 1L)
            assertFalse(GgufFileHeaderValidator.isSupportedHeader(file))
            writeHeader(file, version = 3, tensors = Long.MAX_VALUE, metadata = 1L)
            assertFalse(GgufFileHeaderValidator.isSupportedHeader(file))
            writeHeader(file, version = 3, tensors = 1L, metadata = Long.MAX_VALUE)
            assertFalse(GgufFileHeaderValidator.isSupportedHeader(file))
        } finally {
            file.delete()
        }
    }

    @Test
    fun rejectsTruncatedHeaders() {
        val file = File.createTempFile("phoenix-header-", ".gguf")
        try {
            file.writeBytes(byteArrayOf(0x47, 0x47, 0x55, 0x46))
            assertFalse(GgufFileHeaderValidator.isSupportedHeader(file))
        } finally {
            file.delete()
        }
    }

    private fun writeHeader(
        file: File,
        version: Int,
        tensors: Long,
        metadata: Long,
        magic: ByteArray = byteArrayOf(0x47, 0x47, 0x55, 0x46)
    ) {
        val header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
            .put(magic)
            .putInt(version)
            .putLong(tensors)
            .putLong(metadata)
            .array()
        FileOutputStream(file).use { output ->
            output.write(header)
            output.write(ByteArray(1024 * 1024 - header.size))
        }
    }
}
