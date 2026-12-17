package app.socialos.media

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class WhatsAppMediaZipReaderTest {
    @Test
    fun matchesAttachmentByCaseInsensitiveBasenameWithoutExtracting() {
        val dir = Files.createTempDirectory("phoenix-zip-test").toFile()
        try {
            val zip = createZip(dir, "WhatsApp/Media/IMG-01.JPG" to "image-bytes")
            val result = WhatsAppMediaZipReader.inspect(zip, listOf("img-01.jpg"))
            assertEquals(MediaZipMatch.Available("WhatsApp/Media/IMG-01.JPG", 11L), result["img-01.jpg"])
            assertEquals(listOf("export.zip"), dir.listFiles().orEmpty().map { it.name })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun matchesUnicodeFilenameAfterCanonicalNormalisationAndWindowsPathSeparator() {
        val dir = Files.createTempDirectory("phoenix-zip-test").toFile()
        try {
            val zip = createZip(dir, "WhatsApp\\Media\\résumé final.pdf" to "document")
            val result = WhatsAppMediaZipReader.inspect(zip, listOf("résumé final.pdf"))
            assertTrue(result["résumé final.pdf"] is MediaZipMatch.Available)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun reportsDuplicateBasenamesAsAmbiguous() {
        val dir = Files.createTempDirectory("phoenix-zip-test").toFile()
        try {
            val zip = createZip(dir, "one/IMG-01.jpg" to "a", "two/IMG-01.jpg" to "b")
            val result = WhatsAppMediaZipReader.inspect(zip, listOf("IMG-01.jpg"))
            assertEquals(MediaZipMatch.Ambiguous, result["IMG-01.jpg"])
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun doesNotMatchUnsafeTraversalEntries() {
        val dir = Files.createTempDirectory("phoenix-zip-test").toFile()
        try {
            val zip = createZip(dir, "../IMG-01.jpg" to "unsafe")
            val result = WhatsAppMediaZipReader.inspect(zip, listOf("IMG-01.jpg"))
            assertEquals(MediaZipMatch.Missing, result["IMG-01.jpg"])
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun unrelatedOversizedFilesDoNotBlockAValidRequestedAttachment() {
        val dir = Files.createTempDirectory("phoenix-zip-test").toFile()
        try {
            val zip = createZip(dir, "wanted.jpg" to "1234", "unrelated.bin" to "123456")
            val result = WhatsAppMediaZipReader.inspect(
                zip, listOf("wanted.jpg"), maxEntryBytes = 4, maxTotalExpandedBytes = 100
            )
            assertEquals(MediaZipMatch.Available("wanted.jpg", 4L), result["wanted.jpg"])
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun unsafeEntriesStillCountTowardTotalExpansionLimit() {
        val dir = Files.createTempDirectory("phoenix-zip-test").toFile()
        try {
            val zip = createZip(dir, "../unsafe.bin" to "123456", "wanted.jpg" to "x")
            val result = runCatching {
                WhatsAppMediaZipReader.inspect(
                    zip, listOf("wanted.jpg"), maxTotalExpandedBytes = 5
                )
            }
            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("expands beyond"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun reportsHighlyCompressedRequestedFileAsRejected() {
        val dir = Files.createTempDirectory("phoenix-zip-test").toFile()
        try {
            val zip = createZip(dir, "compressed.jpg" to "a".repeat(16_384))
            val result = WhatsAppMediaZipReader.inspect(
                zip, listOf("compressed.jpg"), maxEntryBytes = 20_000, maxTotalExpandedBytes = 30_000
            )
            assertTrue(result["compressed.jpg"] is MediaZipMatch.Rejected)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun reportsRequestedOversizedAttachmentAsRejected() {
        val dir = Files.createTempDirectory("phoenix-zip-test").toFile()
        try {
            val zip = createZip(dir, "large.jpg" to "123456")
            val result = WhatsAppMediaZipReader.inspect(
                zip, listOf("large.jpg"), maxEntryBytes = 4, maxTotalExpandedBytes = 100
            )
            assertTrue(result["large.jpg"] is MediaZipMatch.Rejected)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun revalidatesCompressionRatioImmediatelyBeforeProcessing() = runBlocking {
        val dir = Files.createTempDirectory("phoenix-zip-test").toFile()
        val cache = File(dir, "cache").apply { mkdirs() }
        try {
            val zip = createZip(dir, "compressed.jpg" to "a".repeat(16_384))
            val forgedMatch = MediaZipMatch.Available("compressed.jpg", 16_384L)
            val result = runCatching {
                WhatsAppMediaZipReader.process(zip, forgedMatch, cache) { it.length() }
            }
            assertTrue(result.isFailure)
            assertTrue(cache.listFiles().orEmpty().isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun processesMatchedEntryThroughTemporaryStagingAndDeletesIt() = runBlocking {
        val dir = Files.createTempDirectory("phoenix-zip-test").toFile()
        val cache = File(dir, "cache").apply { mkdirs() }
        try {
            val zip = createZip(dir, "IMG-01.jpg" to "image-bytes")
            val match = WhatsAppMediaZipReader.inspect(zip, listOf("IMG-01.jpg")).getValue("IMG-01.jpg")
            val content = WhatsAppMediaZipReader.process(zip, match, cache) { staged ->
                assertTrue(staged.exists())
                staged.readText()
            }
            assertEquals("image-bytes", content)
            assertTrue(cache.listFiles().orEmpty().isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun matchesCanonicallyEquivalentUnicodeFilenames() {
        val dir = Files.createTempDirectory("phoenix-zip-test").toFile()
        try {
            val composed = "caf\u00E9.jpg"
            val decomposed = "cafe\u0301.jpg"
            val zip = createZip(dir, "WhatsApp/Media/$composed" to "image-bytes")

            val result = WhatsAppMediaZipReader.inspect(zip, listOf(decomposed))

            assertEquals(MediaZipMatch.Available("WhatsApp/Media/$composed", 11L), result[decomposed])
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun canonicalUnicodeMatchingIsSymmetricForRequestedAndStoredNames() {
        val dir = Files.createTempDirectory("phoenix-zip-test").toFile()
        try {
            val composed = "caf\u00E9.jpg"
            val decomposed = "cafe\u0301.jpg"
            val zip = createZip(dir, "WhatsApp/Media/$decomposed" to "image-bytes")

            val result = WhatsAppMediaZipReader.inspect(zip, listOf(composed))

            assertEquals(MediaZipMatch.Available("WhatsApp/Media/$decomposed", 11L), result[composed])
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun matchesWindowsStyleZipEntryPathsByBasename() {
        val dir = Files.createTempDirectory("phoenix-zip-test").toFile()
        try {
            val zip = createZip(dir, "WhatsApp\\Media\\IMG-01.JPG" to "image-bytes")
            val result = WhatsAppMediaZipReader.inspect(zip, listOf("img-01.jpg"))

            assertEquals(MediaZipMatch.Available("WhatsApp\\Media\\IMG-01.JPG", 11L), result["img-01.jpg"])
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun createZip(dir: File, vararg files: Pair<String, String>): File {
        val zip = File(dir, "export.zip")
        ZipOutputStream(zip.outputStream()).use { output ->
            files.forEach { (name, content) ->
                output.putNextEntry(ZipEntry(name))
                output.write(content.toByteArray())
                output.closeEntry()
            }
        }
        return zip
    }
}
