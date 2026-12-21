package app.socialos.media

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun ownedTemporaryBytesExcludeUnrelatedFilesAndDirectories() {
        val directory = Files.createTempDirectory("phoenix-cache-size").toFile()
        try {
            directory.resolve("phoenix-media-a.tmp").writeBytes(ByteArray(7))
            directory.resolve("phoenix-zip-import-b.tmp").writeBytes(ByteArray(11))
            directory.resolve("other.tmp").writeBytes(ByteArray(13))
            directory.resolve("phoenix-media-folder").mkdirs()
            assertEquals(18L, TemporaryMediaCacheCleanup.ownedTemporaryBytes(directory))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun fullWipeCleanupRemovesOwnedTemporaryFilesButPreservesOtherCacheContent() {
        val directory = Files.createTempDirectory("phoenix-full-wipe").toFile()
        try {
            val recentMedia = directory.resolve("phoenix-media-recent.tmp").apply { writeText("media") }
            val recentZip = directory.resolve("phoenix-zip-import-recent.tmp").apply { writeText("zip") }
            val unrelated = directory.resolve("user-document.tmp").apply { writeText("keep") }
            val model = directory.resolve("local-model.bin").apply { writeText("model") }

            assertEquals(2, TemporaryMediaCacheCleanup.deleteAllOwnedTemporaryFiles(directory))
            assertFalse(recentMedia.exists())
            assertFalse(recentZip.exists())
            assertTrue(unrelated.exists())
            assertTrue(model.exists())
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

    @Test fun videoSamplingUsesAtMostThreeRepresentativeTimes() {
        assertEquals(listOf(0L), LocalMediaVideoAnalyzer.sampledVideoFrameTimes(0L))
        assertEquals(listOf(0L), LocalMediaVideoAnalyzer.sampledVideoFrameTimes(1L))
        assertEquals(listOf(0L, 15_000L, 29_999L), LocalMediaVideoAnalyzer.sampledVideoFrameTimes(30_000L))
        assertEquals(listOf(0L, 1L, 2L), LocalMediaVideoAnalyzer.sampledVideoFrameTimes(3L))
    }

    @Test fun videoAnalyserSupportsOnlyKnownLocalVideoMimeTypes() {
        assertTrue(LocalMediaVideoAnalyzer.supportsVideo("video/mp4"))
        assertTrue(LocalMediaVideoAnalyzer.supportsVideo("video/mp4; codecs=avc1"))
        assertTrue(LocalMediaVideoAnalyzer.supportsVideo("video/quicktime"))
        assertTrue(LocalMediaVideoAnalyzer.supportsVideo("video/3gpp"))
        assertTrue(!LocalMediaVideoAnalyzer.supportsVideo("video/x-matroska"))
        assertTrue(!LocalMediaVideoAnalyzer.supportsVideo("image/gif"))
    }

    @Test fun videoDurationMustStayWithinTheThreeMinuteBudget() {
        assertTrue(LocalMediaVideoAnalyzer.supportsDuration(1L))
        assertTrue(LocalMediaVideoAnalyzer.supportsDuration(180_000L))
        assertTrue(!LocalMediaVideoAnalyzer.supportsDuration(0L))
        assertTrue(!LocalMediaVideoAnalyzer.supportsDuration(180_001L))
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
