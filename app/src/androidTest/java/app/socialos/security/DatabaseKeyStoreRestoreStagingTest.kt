package app.socialos.security

import androidx.test.platform.app.InstrumentationRegistry
import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class DatabaseKeyStoreRestoreStagingTest {
    @Test
    fun stagingAndDiscardingNeverChangesTheActivePassphrase() {
        // The instrumentation APK has its own app UID, preferences and Keystore namespace.
        // Keep this test isolated from the user's installed PhoenixOS archive.
        val context = isolatedContext()
        val preferences = context.getSharedPreferences("phoenixos_secure", android.content.Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        context.getDatabasePath("phoenixos.db").delete()

        val active = DatabaseKeyStore.getOrCreatePassphrase(context)
        val restored = ByteArray(32) { (it * 7 + 3).toByte() }
        try {
            DatabaseKeyStore.stageRestoredPassphrase(context, restored)
            assertTrue(DatabaseKeyStore.hasStagedRestoredPassphrase(context))
            assertArrayEquals(active, DatabaseKeyStore.getOrCreatePassphrase(context))

            val duplicateStage = runCatching {
                DatabaseKeyStore.stageRestoredPassphrase(context, ByteArray(32) { 8 })
            }.exceptionOrNull()
            assertTrue(duplicateStage is IllegalStateException)
            assertArrayEquals(active, DatabaseKeyStore.getOrCreatePassphrase(context))

            DatabaseKeyStore.discardStagedRestoredPassphrase(context)
            assertFalse(DatabaseKeyStore.hasStagedRestoredPassphrase(context))
            assertArrayEquals(active, DatabaseKeyStore.getOrCreatePassphrase(context))

            DatabaseKeyStore.stageRestoredPassphrase(context, restored)
            DatabaseKeyStore.commitStagedRestoredPassphrase(context)
            assertFalse(DatabaseKeyStore.hasStagedRestoredPassphrase(context))
            assertArrayEquals(restored, DatabaseKeyStore.getOrCreatePassphrase(context))
        } finally {
            active.fill(0)
            restored.fill(0)
            preferences.edit().clear().commit()
            context.deleteDatabase("phoenixos.db")
        }
    }

    @Test
    fun tamperedStagedKeyCannotReplaceTheActivePassphrase() {
        val context = InstrumentationRegistry.getInstrumentation().context
        val preferences = context.getSharedPreferences("phoenixos_secure", android.content.Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        context.deleteDatabase("phoenixos.db")

        val active = DatabaseKeyStore.getOrCreatePassphrase(context)
        try {
            DatabaseKeyStore.stageRestoredPassphrase(context, ByteArray(32) { 5 })
            preferences.edit().putString("pending_restore_wrapped_db_key", "tampered").commit()

            val error = runCatching {
                DatabaseKeyStore.commitStagedRestoredPassphrase(context)
            }.exceptionOrNull()

            assertTrue(error is DatabaseKeyUnavailableException)
            assertTrue(DatabaseKeyStore.hasStagedRestoredPassphrase(context))
            assertArrayEquals(active, DatabaseKeyStore.getOrCreatePassphrase(context))
        } finally {
            active.fill(0)
            preferences.edit().clear().commit()
            context.deleteDatabase("phoenixos.db")
        }
    }

    @Test
    fun refusesToStageMalformedPassphraseWithoutCreatingPendingState() {
        val context = InstrumentationRegistry.getInstrumentation().context
        val preferences = context.getSharedPreferences("phoenixos_secure", android.content.Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        context.deleteDatabase("phoenixos.db")

        val error = runCatching {
            DatabaseKeyStore.stageRestoredPassphrase(context, ByteArray(31))
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertFalse(DatabaseKeyStore.hasStagedRestoredPassphrase(context))
    }

    @Test
    fun concurrentRestoreStagingAllowsOnlyOnePendingKey() {
        val context = InstrumentationRegistry.getInstrumentation().context
        val preferences = context.getSharedPreferences("phoenixos_secure", android.content.Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        context.deleteDatabase("phoenixos.db")

        val active = DatabaseKeyStore.getOrCreatePassphrase(context)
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
                        DatabaseKeyStore.stageRestoredPassphrase(context, candidate)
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
            assertTrue(DatabaseKeyStore.hasStagedRestoredPassphrase(context))
            assertArrayEquals(active, DatabaseKeyStore.getOrCreatePassphrase(context))
        } finally {
            start.countDown()
            executor.shutdownNow()
            active.fill(0)
            candidates.forEach { it.fill(0) }
            preferences.edit().clear().commit()
            context.deleteDatabase("phoenixos.db")
        }
    }


    /**
     * Use the target app's storage provider with test-only names. This avoids the
     * instrumentation APK's SharedPreferences write path and never clears PhoenixOS's
     * real preferences or database, even when tests are run on a developer device.
     */
    private fun isolatedContext(): Context {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        return object : ContextWrapper(target) {
            override fun getSharedPreferences(name: String, mode: Int) =
                baseContext.getSharedPreferences("phoenixos_restore_test_$name", mode)

            override fun getDatabasePath(name: String) =
                baseContext.getDatabasePath("phoenixos_restore_test_$name")
        }
    }

}
