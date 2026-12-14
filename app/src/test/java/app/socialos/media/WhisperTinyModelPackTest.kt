package app.socialos.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class WhisperTinyModelPackTest {
    @Test
    fun validatesOnlyCompletePlausibleModelPack() {
        val root = Files.createTempDirectory("phoenix-whisper-pack").toFile()
        val incomplete = File(root, "incomplete").apply { mkdirs() }
        try {
            assertFalse(WhisperTinyModelPack.validate(incomplete))
            assertNull(WhisperTinyModelPack.metadata(incomplete))

            val valid = File(root, "valid").apply { mkdirs() }
            createSizedFile(File(valid, WhisperTinyModelPack.ENCODER_FILE), 1L * 1024L * 1024L)
            createSizedFile(File(valid, WhisperTinyModelPack.DECODER_FILE), 50L * 1024L * 1024L)
            createSizedFile(File(valid, WhisperTinyModelPack.TOKENS_FILE), 100L * 1024L)
            assertTrue(WhisperTinyModelPack.validate(valid))
            assertNotNull(WhisperTinyModelPack.metadata(valid))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsArchiveTraversalBeforeWritingModelFiles() {
        val root = Files.createTempDirectory("phoenix-whisper-install").toFile()
        val archive = ByteArrayOutputStream().also { bytes ->
            ZipOutputStream(bytes).use { zip ->
                zip.putNextEntry(ZipEntry("../${WhisperTinyModelPack.ENCODER_FILE}"))
                zip.write(byteArrayOf(1, 2, 3))
                zip.closeEntry()
            }
        }.toByteArray()
        try {
            val error = runCatching {
                WhisperTinyModelPack.install(ByteArrayInputStream(archive), root)
            }.exceptionOrNull()
            assertNotNull(error)
            assertFalse(File(root, WhisperTinyModelPack.MODEL_ID).exists())
            assertTrue(root.listFiles().orEmpty().none { it.name.endsWith(".staging") })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsDuplicateRequiredFiles() {
        val root = Files.createTempDirectory("phoenix-whisper-duplicates").toFile()
        val archive = ByteArrayOutputStream().also { bytes ->
            ZipOutputStream(bytes).use { zip ->
                repeat(2) {
                    zip.putNextEntry(ZipEntry("${if (it == 0) "model" else "alternate"}/${WhisperTinyModelPack.ENCODER_FILE}"))
                    zip.write(byteArrayOf(1))
                    zip.closeEntry()
                }
            }
        }.toByteArray()
        try {
            val error = runCatching {
                WhisperTinyModelPack.install(ByteArrayInputStream(archive), root)
            }.exceptionOrNull()
            assertNotNull(error)
        } finally {
            root.deleteRecursively()
        }
    }

    private fun createSizedFile(file: File, length: Long) {
        RandomAccessFile(file, "rw").use { it.setLength(length) }
    }
}
