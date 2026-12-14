package app.socialos.intelligence

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LocalModelFileIdentityTest {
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
            assertNotEquals(original.edgeFingerprint, replacement.edgeFingerprint)
            assertNotEquals(original, replacement)
        } finally {
            file.delete()
        }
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
