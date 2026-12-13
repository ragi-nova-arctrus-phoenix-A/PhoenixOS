package app.socialos.media

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TemporaryMediaProcessorTest {
    @Test
    fun stagedFileExistsOnlyDuringAnalysisAndIsDeletedAfterward() = runBlocking {
        val directory = Files.createTempDirectory("phoenix-media-test").toFile()
        try {
            val result = TemporaryMediaProcessor.stageAndProcess(
                ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)),
                directory
            ) { staged ->
                assertTrue(staged.exists())
                assertEquals(4L, staged.length())
                "analysed"
            }
            assertEquals("analysed", result)
            assertEquals(0, directory.listFiles()?.size ?: 0)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun rejectsOversizedInputAndStillDeletesTemporaryFile() = runBlocking {
        val directory = Files.createTempDirectory("phoenix-media-limit").toFile()
        try {
            var rejected = false
            try {
                TemporaryMediaProcessor.stageAndProcess(
                    ByteArrayInputStream(ByteArray(16)),
                    directory,
                    maxBytes = 8
                ) { error("Analyzer must not run for oversized input") }
            } catch (_: TemporaryMediaProcessor.MediaTooLargeException) {
                rejected = true
            }
            assertTrue(rejected)
            assertEquals(0, directory.listFiles()?.size ?: 0)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun startupCleanupRemovesOnlyPhoenixTemporaryFiles() {
        val directory = Files.createTempDirectory("phoenix-media-clean").toFile()
        try {
            val abandoned = File(directory, "phoenix-media-abandoned.tmp").apply { writeText("temp") }
            val unrelated = File(directory, "user-export.txt").apply { writeText("keep") }
            assertEquals(1, TemporaryMediaProcessor.deleteAbandonedTemporaryFiles(directory))
            assertFalse(abandoned.exists())
            assertTrue(unrelated.exists())
        } finally {
            directory.deleteRecursively()
        }
    }
}
