package app.socialos.media

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemporaryMediaCacheCleanupTest {
    @Test fun deletesOnlyOldPhoenixTemporaryFiles() {
        val directory = Files.createTempDirectory("phoenix-cache-test").toFile()
        try {
            val staleMedia = directory.resolve("phoenix-media-old.tmp").apply { writeText("x"); setLastModified(1L) }
            val staleZip = directory.resolve("phoenix-zip-import-old.tmp").apply { writeText("x"); setLastModified(1L) }
            val recent = directory.resolve("phoenix-media-active.tmp").apply { writeText("x") }
            val unrelated = directory.resolve("user-file.tmp").apply { writeText("x"); setLastModified(1L) }

            assertEquals(2, TemporaryMediaCacheCleanup.deleteStaleTemporaryFiles(
                directory,
                nowMillis = TemporaryMediaCacheCleanup.STALE_AFTER_MILLIS + 2L
            ))
            assertTrue(!staleMedia.exists())
            assertTrue(!staleZip.exists())
            assertTrue(recent.exists())
            assertTrue(unrelated.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun gifSamplingUsesAtMostThreeRepresentativeTimes() {
        assertEquals(listOf(0), LocalMediaImageAnalyzer.sampledGifFrameTimes(0))
        assertEquals(listOf(0), LocalMediaImageAnalyzer.sampledGifFrameTimes(1))
        assertEquals(listOf(0, 500, 999), LocalMediaImageAnalyzer.sampledGifFrameTimes(1000))
        assertEquals(listOf(0, 1, 2), LocalMediaImageAnalyzer.sampledGifFrameTimes(3))
    }

    @Test fun visualAnalyserSupportsOnlyKnownStillImageMimeTypes() {
        assertTrue(LocalMediaImageAnalyzer.supportsVisualLabels("image/jpeg"))
        assertTrue(LocalMediaImageAnalyzer.supportsVisualLabels("image/png"))
        assertTrue(LocalMediaImageAnalyzer.supportsVisualLabels("image/webp"))
        assertTrue(LocalMediaImageAnalyzer.supportsVisualLabels("image/gif"))
        assertTrue(!LocalMediaImageAnalyzer.supportsVisualLabels("video/mp4"))
        assertTrue(!LocalMediaImageAnalyzer.supportsVisualLabels("audio/ogg"))
    }
}
