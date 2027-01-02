package app.socialos.media

import org.junit.Assert.assertEquals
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
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class WhisperTinyModelPackTest {
    @Test
    fun upstreamOpenAiWhisperLicenseMatchesPinnedBytesAndDigest() {
        val file = Files.createTempFile("phoenix-whisper-license", ".txt").toFile()
        try {
            file.writeText(MIT_LICENSE)
            assertEquals(1_063L, file.length())
            assertEquals("b5d65a59060e68c4ff940e1eddfa6f94b2d68fdf58ed7f4dd57721c997e35e9d", sha256(file))
        } finally {
            file.delete()
        }
    }

    @Test
    fun validatesOnlyCompletePlausibleModelPackWithPinnedChecksums() {
        val root = Files.createTempDirectory("phoenix-whisper-pack").toFile()
        val incomplete = File(root, "incomplete").apply { mkdirs() }
        try {
            assertFalse(WhisperTinyModelPack.validate(incomplete))
            assertNull(WhisperTinyModelPack.metadata(incomplete))

            val valid = File(root, "valid").apply { mkdirs() }
            val fixture = createFixture(valid)
            assertTrue(WhisperTinyModelPack.validate(valid, fixture.hashes, fixture.sizes))
            // Synthetic fixture hashes are deliberately not accepted as the production model.
            assertNull(WhisperTinyModelPack.metadata(valid))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsModelTamperingEvenWhenNamesAndSizesStillMatch() {
        val root = Files.createTempDirectory("phoenix-whisper-tamper").toFile()
        try {
            val fixture = createFixture(root)
            assertTrue(WhisperTinyModelPack.validate(root, fixture.hashes, fixture.sizes))
            RandomAccessFile(File(root, WhisperTinyModelPack.DECODER_FILE), "rw").use {
                it.seek(0)
                it.write(1)
            }
            assertFalse(WhisperTinyModelPack.validate(root, fixture.hashes, fixture.sizes))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsChecksumManifestMismatchAndMissingLicense() {
        val root = Files.createTempDirectory("phoenix-whisper-manifest").toFile()
        try {
            val fixture = createFixture(root)
            File(root, WhisperTinyModelPack.CHECKSUMS_FILE).writeText(
                "0".repeat(64) + "  ${WhisperTinyModelPack.ENCODER_FILE}\n"
            )
            assertFalse(WhisperTinyModelPack.validate(root, fixture.hashes, fixture.sizes))
            createFixture(root)
            File(root, WhisperTinyModelPack.LICENSE_FILE).delete()
            assertFalse(WhisperTinyModelPack.validate(root, fixture.hashes, fixture.sizes))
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
    fun rejectsNestedRequiredFilesAndUnexpectedArchiveEntries() {
        val root = Files.createTempDirectory("phoenix-whisper-entry-policy").toFile()
        val archives = listOf(
            ByteArrayOutputStream().also { bytes ->
                ZipOutputStream(bytes).use { zip ->
                    zip.putNextEntry(ZipEntry("nested/${WhisperTinyModelPack.ENCODER_FILE}"))
                    zip.write(byteArrayOf(1))
                    zip.closeEntry()
                }
            }.toByteArray(),
            ByteArrayOutputStream().also { bytes ->
                ZipOutputStream(bytes).use { zip ->
                    zip.putNextEntry(ZipEntry("unexpected.txt"))
                    zip.write(byteArrayOf(1))
                    zip.closeEntry()
                }
            }.toByteArray()
        )
        try {
            archives.forEach { archive ->
                val error = runCatching {
                    WhisperTinyModelPack.install(ByteArrayInputStream(archive), root)
                }.exceptionOrNull()
                assertNotNull(error)
                assertFalse(File(root, WhisperTinyModelPack.MODEL_ID).exists())
                assertTrue(root.listFiles().orEmpty().none { it.name.endsWith(".staging") })
            }
        } finally {
            root.deleteRecursively()
        }
    }

    private data class Fixture(val hashes: Map<String, String>, val sizes: Map<String, Long>)

    private fun createFixture(directory: File): Fixture {
        val sizes = mapOf(
            WhisperTinyModelPack.ENCODER_FILE to 1L * 1024L * 1024L,
            WhisperTinyModelPack.DECODER_FILE to 50L * 1024L * 1024L,
            WhisperTinyModelPack.TOKENS_FILE to 100L * 1024L,
            WhisperTinyModelPack.LICENSE_FILE to 1_063L
        )
        sizes.filterKeys { it != WhisperTinyModelPack.LICENSE_FILE }
            .forEach { (name, size) -> createSizedFile(File(directory, name), size) }
        File(directory, WhisperTinyModelPack.LICENSE_FILE).writeText(MIT_LICENSE)
        val hashes = sizes.keys.associateWith { sha256(File(directory, it)) }
        File(directory, WhisperTinyModelPack.CHECKSUMS_FILE).writeText(
            hashes.toSortedMap().entries.joinToString("\n", postfix = "\n") { "${it.value}  ${it.key}" }
        )
        return Fixture(hashes, sizes)
    }

    private fun createSizedFile(file: File, length: Long) {
        RandomAccessFile(file, "rw").use { it.setLength(length) }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }
    private companion object {
        const val MIT_LICENSE = """MIT License

Copyright (c) 2022 OpenAI

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
"""
    }

}
