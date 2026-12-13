package app.socialos.security

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DurableRestoreJournalStoreTest {
    @Test
    fun writesAndReadsJournalAcrossStoreInstances() {
        withJournalFile { file ->
            val expected = sampleJournal()
            DurableRestoreJournalStore(file).write(expected)

            val actual = DurableRestoreJournalStore(file).read()

            assertEquals(expected, actual)
        }
    }

    @Test
    fun rejectsCorruptJournalInsteadOfTreatingItAsAbsent() {
        withJournalFile { file ->
            DurableRestoreJournalStore(file).write(sampleJournal())
            val bytes = file.readBytes()
            bytes[bytes.lastIndex] = (bytes.last().toInt() xor 0x20).toByte()
            file.writeBytes(bytes)

            val error = runCatching { DurableRestoreJournalStore(file).read() }.exceptionOrNull()

            assertTrue(error is IllegalArgumentException)
        }
    }

    @Test
    fun deleteRemovesTheJournalAndSubsequentReadReturnsNull() {
        withJournalFile { file ->
            val store = DurableRestoreJournalStore(file)
            store.write(sampleJournal())

            store.delete()

            assertNull(store.read())
            assertFalse(file.exists())
        }
    }

    private fun sampleJournal() = RestoreJournal(
        transactionId = UUID.randomUUID().toString(),
        phase = RestorePhase.VALIDATED,
        previousDatabaseSha256 = digest("previous-db"),
        candidateDatabaseSha256 = digest("candidate-db"),
        previousWrappedKeySha256 = digest("previous-wrapped-key"),
        candidateWrappedKeySha256 = digest("candidate-wrapped-key"),
        createdAtEpochMillis = 100L,
        updatedAtEpochMillis = 101L
    )

    private fun digest(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private fun withJournalFile(block: (File) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "restore-journal-test-${UUID.randomUUID()}")
        check(directory.mkdirs())
        val file = File(directory, "restore.journal")
        try {
            block(file)
        } finally {
            directory.deleteRecursively()
        }
    }
}
