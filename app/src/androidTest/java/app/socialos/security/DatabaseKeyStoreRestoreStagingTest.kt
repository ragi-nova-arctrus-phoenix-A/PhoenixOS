package app.socialos.security

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseKeyStoreRestoreStagingTest {
    @Test
    fun stagingAndDiscardingNeverChangesTheActivePassphrase() {
        // The instrumentation APK has its own app UID, preferences and Keystore namespace.
        // Keep this test isolated from the user's installed PhoenixOS archive.
        val context = InstrumentationRegistry.getInstrumentation().context
        val preferences = context.getSharedPreferences("phoenixos_secure", android.content.Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        context.deleteDatabase("phoenixos.db")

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
}
