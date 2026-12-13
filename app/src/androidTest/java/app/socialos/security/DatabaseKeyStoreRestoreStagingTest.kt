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
