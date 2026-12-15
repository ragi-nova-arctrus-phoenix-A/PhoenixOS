package app.socialos.intelligence

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LocalModelFileIdentityTest {
    @Test
    fun identityIsStableForAnUnchangedModelFile() {
        val file = File.createTempFile("phoenix-model", ".litertlm")
        try {
            file.writeBytes(ByteArray(256 * 1024) { (it % 251).toByte() })
            val first = LocalModelFileIdentity.from(file)
            val second = LocalModelFileIdentity.from(file)

            assertEquals(first, second)
        } finally {
            file.delete()
        }
    }

    @Test
    fun repeatedIdentitySnapshotsRemainStableForUnchangedFile() {
        val file = File.createTempFile("phoenix-model", ".litertlm")
        try {
            file.writeBytes(ByteArray(768 * 1024) { ((it * 31) % 251).toByte() })

            val snapshots = List(4) { LocalModelFileIdentity.from(file) }

            assertEquals(1, snapshots.distinct().size)
        } finally {
            file.delete()
        }
    }

    @Test
    fun identityChangesWhenModelIsReplacedAtTheSamePathWithDifferentSize() {
        val file = File.createTempFile("phoenix-model", ".litertlm")
        try {
            file.writeText("first model contents")
            val original = LocalModelFileIdentity.from(file)

            file.writeText("replacement model with a different size")
            val replacement = LocalModelFileIdentity.from(file)

            assertEquals(original.canonicalPath, replacement.canonicalPath)
            assertNotEquals(original, replacement)
        } finally {
            file.delete()
        }
    }

    @Test
    fun identityChangesWhenSameSizeModelIsReplacedWithNewTimestamp() {
        val file = File.createTempFile("phoenix-model", ".litertlm")
        try {
            file.writeText("same-size")
            val original = LocalModelFileIdentity.from(file)
            val changedTimestamp = original.lastModifiedMillis + 5_000L
            assertEquals(true, file.setLastModified(changedTimestamp))

            val replacement = LocalModelFileIdentity.from(file)
            assertEquals(original.byteLength, replacement.byteLength)
            assertNotEquals(original, replacement)
        } finally {
            file.delete()
        }
    }

    @Test
    fun identityDetectsSameSizeReplacementEvenWhenTimestampIsPreserved() {
        val file = File.createTempFile("phoenix-model", ".litertlm")
        try {
            file.writeBytes(ByteArray(128 * 1024) { 1 })
            val original = LocalModelFileIdentity.from(file)
            val originalTimestamp = file.lastModified()

            file.writeBytes(ByteArray(128 * 1024) { 2 })
            assertEquals(true, file.setLastModified(originalTimestamp))

            val replacement = LocalModelFileIdentity.from(file)
            assertEquals(original.byteLength, replacement.byteLength)
            assertEquals(original.lastModifiedMillis, replacement.lastModifiedMillis)
            assertNotEquals(original.sampledFingerprint, replacement.sampledFingerprint)
            assertNotEquals(original, replacement)
        } finally {
            file.delete()
        }
    }


    @Test
    fun identityDetectsSameSizeSameTimestampReplacementInMiddleOfLargeModel() {
        val file = File.createTempFile("phoenix-model", ".litertlm")
        try {
            val originalBytes = ByteArray(512 * 1024) { 3 }
            file.writeBytes(originalBytes)
            val original = LocalModelFileIdentity.from(file)
            val originalTimestamp = file.lastModified()

            // Change only a region away from the beginning and end samples.
            java.io.RandomAccessFile(file, "rw").use { output ->
                output.seek(220L * 1024L)
                output.write(ByteArray(64 * 1024) { 9 })
            }
            assertEquals(true, file.setLastModified(originalTimestamp))

            val replacement = LocalModelFileIdentity.from(file)
            assertEquals(original.byteLength, replacement.byteLength)
            assertEquals(original.lastModifiedMillis, replacement.lastModifiedMillis)
            assertNotEquals(original.sampledFingerprint, replacement.sampledFingerprint)
        } finally {
            file.delete()
        }
    }

    @Test
    fun identityDetectsSameSizeSameTimestampReplacementInQuarterRegion() {
        val file = File.createTempFile("phoenix-model", ".litertlm")
        try {
            file.writeBytes(ByteArray(512 * 1024) { 3 })
            val original = LocalModelFileIdentity.from(file)
            val originalTimestamp = file.lastModified()

            // This region is outside the former prefix, midpoint and suffix windows.
            java.io.RandomAccessFile(file, "rw").use { output ->
                output.seek(100L * 1024L)
                output.write(ByteArray(64 * 1024) { 9 })
            }
            assertEquals(true, file.setLastModified(originalTimestamp))

            val replacement = LocalModelFileIdentity.from(file)
            assertEquals(original.byteLength, replacement.byteLength)
            assertEquals(original.lastModifiedMillis, replacement.lastModifiedMillis)
            assertNotEquals(original.sampledFingerprint, replacement.sampledFingerprint)
        } finally {
            file.delete()
        }
    }

    @Test
    fun identityDetectsSameSizeSameTimestampReplacementInThreeQuarterRegion() {
        val file = File.createTempFile("phoenix-model", ".litertlm")
        try {
            file.writeBytes(ByteArray(512 * 1024) { 4 })
            val original = LocalModelFileIdentity.from(file)
            val originalTimestamp = file.lastModified()

            java.io.RandomAccessFile(file, "rw").use { output ->
                output.seek(340L * 1024L)
                output.write(ByteArray(64 * 1024) { 8 })
            }
            assertEquals(true, file.setLastModified(originalTimestamp))

            val replacement = LocalModelFileIdentity.from(file)
            assertEquals(original.byteLength, replacement.byteLength)
            assertEquals(original.lastModifiedMillis, replacement.lastModifiedMillis)
            assertNotEquals(original.sampledFingerprint, replacement.sampledFingerprint)
        } finally {
            file.delete()
        }
    }

    @Test
    fun modelFileIdentityRevalidationAcceptsUnchangedFile() {
        val file = File.createTempFile("phoenix-model", ".litertlm")
        try {
            file.writeBytes(ByteArray(256 * 1024) { (it % 251).toByte() })
            val expected = LocalModelFileIdentity.from(file)

            assertEquals(true, modelFileMatchesIdentity(file, expected))
        } finally {
            file.delete()
        }
    }

    @Test
    fun modelFileIdentityRevalidationRejectsReplacementDuringLoad() {
        val file = File.createTempFile("phoenix-model", ".litertlm")
        try {
            file.writeBytes(ByteArray(512 * 1024) { 3 })
            val expected = LocalModelFileIdentity.from(file)
            val originalTimestamp = file.lastModified()

            java.io.RandomAccessFile(file, "rw").use { output ->
                output.seek(100L * 1024L)
                output.write(ByteArray(64 * 1024) { 9 })
            }
            assertEquals(true, file.setLastModified(originalTimestamp))

            assertEquals(false, modelFileMatchesIdentity(file, expected))
        } finally {
            file.delete()
        }
    }

    @Test
    fun modelFileIdentityRevalidationRejectsMissingFile() {
        val file = File.createTempFile("phoenix-model", ".litertlm")
        try {
            val expected = LocalModelFileIdentity.from(file)
            assertEquals(true, file.delete())

            assertEquals(false, modelFileMatchesIdentity(file, expected))
        } finally {
            file.delete()
        }
    }

    @Test
    fun invalidatingModelAfterInferenceDiscardsPartialResponse() {
        val invalidated = LocalModelState(
            ready = true,
            generating = true,
            response = "partial response",
            modelName = "local-model.litertlm"
        ).withModelFileInvalidated("The model changed during inference.")

        assertEquals(false, invalidated.ready)
        assertEquals(false, invalidated.generating)
        assertEquals("", invalidated.response)
        assertEquals("The model changed during inference.", invalidated.error)
        assertEquals("local-model.litertlm", invalidated.modelName)
    }

    @Test
    fun rejectsMissingModelFiles() {
        val missing = File.createTempFile("phoenix-model", ".litertlm")
        missing.delete()
        try {
            LocalModelFileIdentity.from(missing)
            throw AssertionError("Expected a missing model file to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
