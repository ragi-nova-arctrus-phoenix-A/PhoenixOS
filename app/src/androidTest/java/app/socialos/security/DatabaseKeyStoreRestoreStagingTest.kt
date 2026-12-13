package app.socialos.security

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class DatabaseKeyStoreRestoreStagingTest {
    @Test
    fun stagingAndDiscardingNeverChangesTheActivePassphrase() {
        val isolated = isolatedStore()
        val active = isolated.store.getOrCreatePassphrase(isolated.context)
        val restored = ByteArray(32) { (it * 7 + 3).toByte() }
        try {
            isolated.store.stageRestoredPassphrase(isolated.context, restored)
            assertTrue(isolated.store.hasStagedRestoredPassphrase(isolated.context))
            assertArrayEquals(active, isolated.store.getOrCreatePassphrase(isolated.context))

            val duplicateStage = runCatching {
                isolated.store.stageRestoredPassphrase(isolated.context, ByteArray(32) { 8 })
            }.exceptionOrNull()
            assertTrue(duplicateStage is IllegalStateException)
            assertArrayEquals(active, isolated.store.getOrCreatePassphrase(isolated.context))

            isolated.store.discardStagedRestoredPassphrase(isolated.context)
            assertFalse(isolated.store.hasStagedRestoredPassphrase(isolated.context))
            assertArrayEquals(active, isolated.store.getOrCreatePassphrase(isolated.context))

            isolated.store.stageRestoredPassphrase(isolated.context, restored)
            isolated.store.commitStagedRestoredPassphrase(isolated.context)
            assertFalse(isolated.store.hasStagedRestoredPassphrase(isolated.context))
            assertArrayEquals(restored, isolated.store.getOrCreatePassphrase(isolated.context))
        } finally {
            active.fill(0)
            restored.fill(0)
            isolated.close()
        }
    }

    @Test
    fun committedRestoreRetainsAuthenticatedRollbackKeyUntilExplicitRetirement() {
        val isolated = isolatedStore()
        val active = isolated.store.getOrCreatePassphrase(isolated.context)
        val candidate = ByteArray(32) { (it * 13 + 9).toByte() }
        val transactionId = "restore-rollback-test-01"
        try {
            val oldFingerprint = isolated.store.getActiveWrappedKeyFingerprint(isolated.context)!!
            isolated.store.stageRestoredPassphrase(isolated.context, candidate, transactionId)

            assertEquals(transactionId, isolated.store.getRestoreTransactionId(isolated.context))
            assertTrue(isolated.store.hasRestoreRollbackMaterial(isolated.context, transactionId))
            assertEquals(oldFingerprint, isolated.store.getRollbackWrappedKeyFingerprint(isolated.context))
            assertArrayEquals(active, isolated.store.getOrCreatePassphrase(isolated.context))

            val candidateFingerprint = isolated.store.getStagedWrappedKeyFingerprint(isolated.context)!!
            isolated.store.commitStagedRestoredPassphrase(
                isolated.context, transactionId, candidateFingerprint
            )

            assertFalse(isolated.store.hasStagedRestoredPassphrase(isolated.context))
            assertTrue(isolated.store.hasRestoreRollbackMaterial(isolated.context, transactionId))
            assertEquals(candidateFingerprint, isolated.store.getActiveWrappedKeyFingerprint(isolated.context))
            assertEquals(oldFingerprint, isolated.store.getRollbackWrappedKeyFingerprint(isolated.context))

            // Replaying the key-commit step after a crash between preference commit and
            // journal checkpoint must be harmless.
            isolated.store.commitStagedRestoredPassphrase(
                isolated.context, transactionId, candidateFingerprint
            )
            assertArrayEquals(candidate, isolated.store.getOrCreatePassphrase(isolated.context))

            isolated.store.restorePreviousPassphrase(
                isolated.context, transactionId, oldFingerprint, candidateFingerprint
            )
            assertEquals(oldFingerprint, isolated.store.getActiveWrappedKeyFingerprint(isolated.context))
            assertFalse(isolated.store.hasRestoreRollbackMaterial(isolated.context, transactionId))
            assertArrayEquals(active, isolated.store.getOrCreatePassphrase(isolated.context))

            // Replaying rollback after the atomic preferences commit is also harmless.
            isolated.store.restorePreviousPassphrase(
                isolated.context, transactionId, oldFingerprint, candidateFingerprint
            )
        } finally {
            active.fill(0)
            candidate.fill(0)
            isolated.close()
        }
    }

    @Test
    fun corruptedRollbackBlobCannotReplaceTheActiveCandidateKey() {
        val isolated = isolatedStore()
        val candidate = ByteArray(32) { (it * 5 + 17).toByte() }
        val transactionId = "restore-corrupt-rollback"
        try {
            isolated.store.getOrCreatePassphrase(isolated.context).fill(0)
            isolated.store.stageRestoredPassphrase(isolated.context, candidate, transactionId)
            val oldFingerprint = isolated.store.getRollbackWrappedKeyFingerprint(isolated.context)!!
            val candidateFingerprint = isolated.store.getStagedWrappedKeyFingerprint(isolated.context)!!
            isolated.store.commitStagedRestoredPassphrase(
                isolated.context, transactionId, candidateFingerprint
            )
            isolated.preferences.edit()
                .putString("restore_rollback_wrapped_db_key", "tampered")
                .commit()

            val error = runCatching {
                isolated.store.restorePreviousPassphrase(
                    isolated.context, transactionId, oldFingerprint, candidateFingerprint
                )
            }.exceptionOrNull()

            assertTrue(error is IllegalStateException)
            assertEquals(candidateFingerprint, isolated.store.getActiveWrappedKeyFingerprint(isolated.context))
            assertArrayEquals(candidate, isolated.store.getOrCreatePassphrase(isolated.context))
        } finally {
            candidate.fill(0)
            isolated.close()
        }
    }

    @Test
    fun rollbackMaterialCannotBeDiscardedBeforeCandidateCommit() {
        val isolated = isolatedStore()
        val active = isolated.store.getOrCreatePassphrase(isolated.context)
        val candidate = ByteArray(32) { 0x37 }
        val transactionId = "restore-retire-test"
        try {
            isolated.store.stageRestoredPassphrase(isolated.context, candidate, transactionId)
            val activeFingerprint = isolated.store.getActiveWrappedKeyFingerprint(isolated.context)!!

            val error = runCatching {
                isolated.store.discardRestoreRollbackMaterial(
                    isolated.context, transactionId, activeFingerprint
                )
            }.exceptionOrNull()

            assertTrue(error is IllegalStateException)
            assertTrue(isolated.store.hasRestoreRollbackMaterial(isolated.context, transactionId))
            assertArrayEquals(active, isolated.store.getOrCreatePassphrase(isolated.context))
        } finally {
            active.fill(0)
            candidate.fill(0)
            isolated.close()
        }
    }

    @Test
    fun rollbackMaterialCanBeRetiredOnlyForTheExpectedCommittedKey() {
        val isolated = isolatedStore()
        val candidate = ByteArray(32) { (it + 41).toByte() }
        val transactionId = "restore-retire-verified"
        try {
            isolated.store.getOrCreatePassphrase(isolated.context).fill(0)
            isolated.store.stageRestoredPassphrase(isolated.context, candidate, transactionId)
            isolated.store.commitStagedRestoredPassphrase(
                isolated.context,
                transactionId,
                isolated.store.getStagedWrappedKeyFingerprint(isolated.context)!!
            )
            val activeFingerprint = isolated.store.getActiveWrappedKeyFingerprint(isolated.context)!!

            val wrongFingerprint = "0".repeat(64)
            val error = runCatching {
                isolated.store.discardRestoreRollbackMaterial(
                    isolated.context, transactionId, wrongFingerprint
                )
            }.exceptionOrNull()
            assertTrue(error is IllegalStateException)
            assertTrue(isolated.store.hasRestoreRollbackMaterial(isolated.context, transactionId))

            isolated.store.discardRestoreRollbackMaterial(
                isolated.context, transactionId, activeFingerprint
            )
            assertFalse(isolated.store.hasRestoreRollbackMaterial(isolated.context, transactionId))
            assertEquals(activeFingerprint, isolated.store.getActiveWrappedKeyFingerprint(isolated.context))

            // Retirement is idempotent once the expected active fingerprint is still present.
            isolated.store.discardRestoreRollbackMaterial(
                isolated.context, transactionId, activeFingerprint
            )
        } finally {
            candidate.fill(0)
            isolated.close()
        }
    }

    @Test
    fun wrongTransactionCannotPromoteOrRestorePreservedKey() {
        val isolated = isolatedStore()
        val active = isolated.store.getOrCreatePassphrase(isolated.context)
        val candidate = ByteArray(32) { 0x51 }
        val transactionId = "correct-restore-transaction"
        try {
            val oldFingerprint = isolated.store.getActiveWrappedKeyFingerprint(isolated.context)!!
            isolated.store.stageRestoredPassphrase(isolated.context, candidate, transactionId)

            val commitError = runCatching {
                isolated.store.commitStagedRestoredPassphrase(isolated.context, "wrong-transaction")
            }.exceptionOrNull()
            val discardError = runCatching {
                isolated.store.discardStagedRestoredPassphrase(isolated.context, "wrong-transaction")
            }.exceptionOrNull()
            val restoreError = runCatching {
                isolated.store.restorePreviousPassphrase(
                    isolated.context,
                    "wrong-transaction",
                    oldFingerprint,
                    isolated.store.getStagedWrappedKeyFingerprint(isolated.context)!!
                )
            }.exceptionOrNull()

            assertTrue(commitError is IllegalStateException)
            assertTrue(discardError is IllegalStateException)
            assertTrue(restoreError is IllegalStateException)
            assertArrayEquals(active, isolated.store.getOrCreatePassphrase(isolated.context))
            assertTrue(isolated.store.hasRestoreRollbackMaterial(isolated.context, transactionId))
        } finally {
            active.fill(0)
            candidate.fill(0)
            isolated.close()
        }
    }

    @Test
    fun stagedRestoreCannotBeDiscardedAfterPromotionWithoutExplicitRollbackDecision() {
        val isolated = isolatedStore()
        val candidate = ByteArray(32) { 0x62 }
        val transactionId = "restore-no-implicit-delete"
        try {
            isolated.store.getOrCreatePassphrase(isolated.context).fill(0)
            isolated.store.stageRestoredPassphrase(isolated.context, candidate, transactionId)
            isolated.store.commitStagedRestoredPassphrase(
                isolated.context,
                transactionId,
                isolated.store.getStagedWrappedKeyFingerprint(isolated.context)!!
            )

            val error = runCatching {
                isolated.store.discardStagedRestoredPassphrase(isolated.context)
            }.exceptionOrNull()

            assertTrue(error is IllegalStateException)
            assertTrue(isolated.store.hasRestoreRollbackMaterial(isolated.context, transactionId))
            assertArrayEquals(candidate, isolated.store.getOrCreatePassphrase(isolated.context))
        } finally {
            candidate.fill(0)
            isolated.close()
        }
    }

    @Test
    fun tamperedStagedKeyCannotReplaceTheActivePassphrase() {
        val isolated = isolatedStore()
        val active = isolated.store.getOrCreatePassphrase(isolated.context)
        try {
            isolated.store.stageRestoredPassphrase(isolated.context, ByteArray(32) { 5 })
            isolated.preferences.edit().putString("pending_restore_wrapped_db_key", "tampered").commit()

            val error = runCatching {
                isolated.store.commitStagedRestoredPassphrase(isolated.context)
            }.exceptionOrNull()

            assertTrue(error is DatabaseKeyUnavailableException)
            assertTrue(isolated.store.hasStagedRestoredPassphrase(isolated.context))
            assertArrayEquals(active, isolated.store.getOrCreatePassphrase(isolated.context))
        } finally {
            active.fill(0)
            isolated.close()
        }
    }

    @Test
    fun refusesToStageMalformedPassphraseWithoutCreatingPendingState() {
        val isolated = isolatedStore()
        try {
            val error = runCatching {
                isolated.store.stageRestoredPassphrase(isolated.context, ByteArray(31))
            }.exceptionOrNull()

            assertTrue(error is IllegalArgumentException)
            assertFalse(isolated.store.hasStagedRestoredPassphrase(isolated.context))
        } finally {
            isolated.close()
        }
    }

    @Test
    fun concurrentRestoreStagingAllowsOnlyOnePendingKey() {
        val isolated = isolatedStore()
        val active = isolated.store.getOrCreatePassphrase(isolated.context)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        val candidates = listOf(
            ByteArray(32) { (it + 11).toByte() },
            ByteArray(32) { (it + 71).toByte() }
        )
        try {
            val attempts = candidates.map { candidate ->
                executor.submit<Boolean> {
                    check(start.await(5, TimeUnit.SECONDS))
                    try {
                        isolated.store.stageRestoredPassphrase(isolated.context, candidate)
                        true
                    } catch (_: IllegalStateException) {
                        false
                    }
                }
            }
            start.countDown()
            val outcomes = attempts.map { it.get(15, TimeUnit.SECONDS) }

            assertEquals(1, outcomes.count { it })
            assertEquals(1, outcomes.count { !it })
            assertTrue(isolated.store.hasStagedRestoredPassphrase(isolated.context))
            assertArrayEquals(active, isolated.store.getOrCreatePassphrase(isolated.context))
        } finally {
            start.countDown()
            executor.shutdownNow()
            active.fill(0)
            candidates.forEach { it.fill(0) }
            isolated.close()
        }
    }

    private fun isolatedStore(): IsolatedStore {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val suffix = UUID.randomUUID().toString().replace("-", "")
        val preferencesName = "phoenixos_restore_test_$suffix"
        val alias = "phoenixos_restore_test_$suffix"
        val databaseName = "phoenixos_restore_test_$suffix.db"
        val preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        check(preferences.edit().clear().commit())
        context.deleteDatabase(databaseName)
        return IsolatedStore(
            context = context,
            preferencesName = preferencesName,
            alias = alias,
            databaseName = databaseName,
            preferences = preferences,
            store = DatabaseKeyStoreBackend(preferencesName, alias, databaseName)
        )
    }

    private data class IsolatedStore(
        val context: Context,
        val preferencesName: String,
        val alias: String,
        val databaseName: String,
        val preferences: android.content.SharedPreferences,
        val store: DatabaseKeyStoreBackend
    ) {
        fun close() {
            preferences.edit().clear().commit()
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            keyStore.deleteEntry(alias)
            context.deleteDatabase(databaseName)
        }
    }
}
