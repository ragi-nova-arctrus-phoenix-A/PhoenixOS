package app.socialos.media

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files

class TemporaryMediaProcessorTest {
    @Test
    fun deletesStagedFileAfterSuccessfulAnalysis() = runBlocking {
        val cache = Files.createTempDirectory("phoenix-media-test").toFile()
        try {
            val result = TemporaryMediaProcessor.stageAndProcess(
                ByteArrayInputStream("media".toByteArray()), cache
            ) { file ->
                assertTrue(file.exists())
                file.readText()
            }
            assertEquals("media", result)
            assertTrue(cache.listFiles().orEmpty().isEmpty())
        } finally {
            cache.deleteRecursively()
        }
    }

    @Test
    fun rejectsOversizedMediaAndCleansTemporaryFile() = runBlocking {
        val cache = Files.createTempDirectory("phoenix-media-test").toFile()
        try {
            val failure = runCatching {
                TemporaryMediaProcessor.stageAndProcess(
                    ByteArrayInputStream(ByteArray(32)), cache, maxBytes = 16
                ) { error("Analyzer must not run for oversized media.") }
            }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException)
            assertTrue(cache.listFiles().orEmpty().isEmpty())
        } finally {
            cache.deleteRecursively()
        }
    }

    @Test
    fun deletesStagedFileWhenAnalyzerThrows() = runBlocking {
        val cache = Files.createTempDirectory("phoenix-media-test").toFile()
        try {
            val failure = runCatching {
                TemporaryMediaProcessor.stageAndProcess(
                    ByteArrayInputStream("media".toByteArray()), cache
                ) { file ->
                    assertTrue(file.exists())
                    error("Analyzer failed.")
                }
            }.exceptionOrNull()
            assertTrue(failure is IllegalStateException)
            assertTrue(cache.listFiles().orEmpty().isEmpty())
        } finally {
            cache.deleteRecursively()
        }
    }

    @Test
    fun deletesStagedFileWhenAnalysisTimesOut() = runBlocking {
        val cache = Files.createTempDirectory("phoenix-media-test").toFile()
        try {
            val failure = runCatching {
                TemporaryMediaProcessor.stageAndProcess(
                    ByteArrayInputStream("media".toByteArray()),
                    cache,
                    timeoutMillis = 25
                ) {
                    kotlinx.coroutines.delay(100)
                    "unreachable"
                }
            }.exceptionOrNull()
            assertTrue(failure is kotlinx.coroutines.TimeoutCancellationException)
            assertTrue(cache.listFiles().orEmpty().isEmpty())
        } finally {
            cache.deleteRecursively()
        }
    }

    @Test
    fun startupCleanupOnlyDeletesPhoenixStagingFiles() {
        val cache = Files.createTempDirectory("phoenix-media-test").toFile()
        try {
            File(cache, "phoenix-media-abandoned.tmp").writeText("temporary")
            val unrelated = File(cache, "keep.txt").apply { writeText("keep") }
            assertEquals(1, TemporaryMediaProcessor.deleteAbandonedTemporaryFiles(cache))
            assertFalse(File(cache, "phoenix-media-abandoned.tmp").exists())
            assertTrue(unrelated.exists())
        } finally {
            cache.deleteRecursively()
        }
    }
}
