package app.socialos.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class EncryptedBackupEnvelopeTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun roundTripRestoresSnapshotAndDatabasePassphrase() {
        val databaseBytes = ByteArray(128 * 1024) { (it % 251).toByte() }
        val passphrase = ByteArray(32) { (it * 3).toByte() }
        val source = File(temporary.root, "snapshot.db").apply { writeBytes(databaseBytes) }
        val backup = File(temporary.root, "phoenix.backup")

        EncryptedBackupEnvelope.encrypt(source, backup, "a-long-test-password".toCharArray(), passphrase)

        assertTrue(backup.isFile)
        assertNotEquals(source.readBytes().toList(), backup.readBytes().toList())
        val restored = EncryptedBackupEnvelope.decrypt(
            backup,
            File(temporary.root, "staging"),
            "a-long-test-password".toCharArray()
        )
        try {
            assertArrayEquals(databaseBytes, restored.databaseFile.readBytes())
            assertArrayEquals(passphrase, restored.databasePassphrase)
        } finally {
            restored.destroy()
        }
    }

    @Test fun wrongPasswordDoesNotExposeRestoredDatabase() {
        val source = File(temporary.root, "snapshot.db").apply { writeBytes(ByteArray(4096) { 7 }) }
        val backup = File(temporary.root, "phoenix.backup")
        EncryptedBackupEnvelope.encrypt(source, backup, "correct-password".toCharArray(), ByteArray(32) { 4 })

        val error = runCatching {
            EncryptedBackupEnvelope.decrypt(
                backup,
                File(temporary.root, "staging"),
                "incorrect-password".toCharArray()
            )
        }.exceptionOrNull()

        assertTrue(error != null)
        assertFalse(File(temporary.root, "staging").listFiles().orEmpty().any { it.name.startsWith("phoenix-restored-db-") })
    }

    @Test fun refusesToOverwriteExistingBackup() {
        val source = File(temporary.root, "snapshot.db").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val backup = File(temporary.root, "phoenix.backup").apply { writeText("keep") }
        val error = runCatching {
            EncryptedBackupEnvelope.encrypt(source, backup, "a-long-test-password".toCharArray(), ByteArray(32))
        }.exceptionOrNull()
        assertTrue(error != null)
        assertEquals("keep", backup.readText())
    }

    @Test fun modifiedBackupDoesNotLeaveRestoredDatabaseBehind() {
        val source = File(temporary.root, "snapshot.db").apply { writeBytes(ByteArray(8192) { (it % 127).toByte() }) }
        val backup = File(temporary.root, "phoenix.backup")
        EncryptedBackupEnvelope.encrypt(source, backup, "correct-password".toCharArray(), ByteArray(32) { 9 })
        val bytes = backup.readBytes()
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 0x40).toByte()
        backup.writeBytes(bytes)

        val staging = File(temporary.root, "staging")
        val error = runCatching {
            EncryptedBackupEnvelope.decrypt(backup, staging, "correct-password".toCharArray())
        }.exceptionOrNull()

        assertTrue(error != null)
        assertFalse(staging.listFiles().orEmpty().any { it.name.startsWith("phoenix-restored-db-") })
    }

    @Test fun rejectsShortPasswordBeforeWritingAnything() {
        val source = File(temporary.root, "snapshot.db").apply { writeBytes(byteArrayOf(1)) }
        val backup = File(temporary.root, "phoenix.backup")
        val error = runCatching {
            EncryptedBackupEnvelope.encrypt(source, backup, "short".toCharArray(), ByteArray(32))
        }.exceptionOrNull()
        assertTrue(error != null)
        assertFalse(backup.exists())
    }
}
