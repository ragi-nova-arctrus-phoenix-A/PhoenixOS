package app.socialos.security

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseFileSetFingerprintObserverTest {
    @Test
    fun mainDatabaseOnlyProducesStableFingerprint() {
        withDatabase { database ->
            database.writeBytes("database-content".toByteArray())
            val observer = DatabaseFileSetFingerprintObserver()

            val first = observer.observe(database)
            val second = observer.observe(database)

            assertEquals(first, second)
            assertEquals(listOf(""), first?.files)
            assertEquals("database-content".length.toLong(), first?.totalBytes)
            assertEquals(64, first?.sha256?.length)
        }
    }

    @Test
    fun everyRecognisedSidecarContributesToTheFingerprint() {
        withDatabase { database ->
            database.writeBytes("main".toByteArray())
            val wal = File(database.path + "-wal")
            wal.writeBytes("wal-one".toByteArray())
            val observer = DatabaseFileSetFingerprintObserver()

            val before = observer.observe(database)
            wal.writeBytes("wal-two".toByteArray())
            val after = observer.observe(database)

            assertNotEquals(before?.sha256, after?.sha256)
            assertEquals(listOf("", "-wal"), after?.files)
            assertEquals(11L, after?.totalBytes)
        }
    }

    @Test
    fun sharedMemoryAndRollbackJournalAreIncluded() {
        withDatabase { database ->
            database.writeBytes(byteArrayOf(1))
            File(database.path + "-shm").writeBytes(byteArrayOf(2, 3))
            File(database.path + "-journal").writeBytes(byteArrayOf(4, 5, 6))

            val result = DatabaseFileSetFingerprintObserver().observe(database)

            assertEquals(listOf("", "-shm", "-journal"), result?.files)
            assertEquals(6L, result?.totalBytes)
        }
    }

    @Test
    fun absentMainAndAbsentSidecarsReturnsNull() {
        withDatabase { database ->
            assertNull(DatabaseFileSetFingerprintObserver().observe(database))
        }
    }

    @Test
    fun sidecarWithoutMainDatabaseIsRejected() {
        withDatabase { database ->
            File(database.path + "-wal").writeBytes(byteArrayOf(1))

            val error = runCatching {
                DatabaseFileSetFingerprintObserver().observe(database)
            }.exceptionOrNull()

            assertTrue(error is IllegalStateException)
        }
    }

    @Test
    fun contentMutationBetweenPassesIsRejected() {
        withDatabase { database ->
            database.writeBytes("before".toByteArray())
            var changed = false
            val observer = DatabaseFileSetFingerprintObserver {
                if (!changed) {
                    database.writeBytes("after".toByteArray())
                    changed = true
                }
            }

            val error = runCatching { observer.observe(database) }.exceptionOrNull()

            assertTrue(error is IllegalStateException)
        }
    }

    @Test
    fun symlinkedDatabaseIsRejected() {
        withDatabase { database ->
            val target = File(database.parentFile, "real-database")
            target.writeBytes(byteArrayOf(1))
            Files.createSymbolicLink(database.toPath(), target.toPath())

            val error = runCatching {
                DatabaseFileSetFingerprintObserver().observe(database)
            }.exceptionOrNull()

            assertTrue(error is IllegalStateException)
        }
    }

    private fun withDatabase(block: (File) -> Unit) {
        val directory = Files.createTempDirectory("phoenix-db-fingerprint").toFile()
        try {
            block(File(directory, "phoenixos.db"))
        } finally {
            directory.deleteRecursively()
        }
    }
}
