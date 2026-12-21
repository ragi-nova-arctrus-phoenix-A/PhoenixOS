package app.socialos.security

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DatabaseKeyStoreLifecycleTest {
    @Test
    fun wrappedDatabasePassphraseIsStableAndNeverStoredAsPlaintext() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val suffix = UUID.randomUUID().toString()
        val preferencesName = "phoenix-key-test-$suffix"
        val alias = "phoenix-key-test-$suffix"
        val databaseName = "phoenix-key-test-$suffix.db"
        val preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        val backend = DatabaseKeyStoreBackend(preferencesName, alias, databaseName)
        var first: ByteArray? = null
        var second: ByteArray? = null

        try {
            val generated = backend.getOrCreatePassphrase(context)
            first = generated
            val wrapped = preferences.getString("wrapped_db_key", null)
            assertNotNull(wrapped)
            assertFalse(
                "The SQLCipher passphrase must not be stored as a plaintext Base64 value.",
                wrapped == Base64.encodeToString(generated, Base64.NO_WRAP)
            )

            val readAgain = backend.getOrCreatePassphrase(context)
            second = readAgain
            assertArrayEquals(generated, readAgain)
        } finally {
            first?.fill(0)
            second?.fill(0)
            preferences.edit().clear().commit()
            KeyStore.getInstance("AndroidKeyStore").apply {
                load(null)
                deleteEntry(alias)
            }
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun fullWipeDestroysOnlyTheScopedWrappingKeyAndWrappedRecords() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val suffix = UUID.randomUUID().toString()
        val preferencesName = "phoenix-key-wipe-test-$suffix"
        val alias = "phoenix-key-wipe-test-$suffix"
        val databaseName = "phoenix-key-wipe-test-$suffix.db"
        val preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        val backend = DatabaseKeyStoreBackend(preferencesName, alias, databaseName)
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

        try {
            backend.getOrCreatePassphrase(context).fill(0)
            assertTrue(keyStore.containsAlias(alias))
            assertTrue(preferences.contains("wrapped_db_key"))

            backend.destroyForFullWipe(context)

            keyStore.load(null)
            assertFalse(keyStore.containsAlias(alias))
            assertTrue(preferences.all.isEmpty())
            // The cleanup operation is safe to repeat after a completed wipe.
            backend.destroyForFullWipe(context)
            assertTrue(preferences.all.isEmpty())
        } finally {
            preferences.edit().clear().commit()
            keyStore.load(null)
            if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun fullWipeRetainsKeyUntilDatabaseAndEverySidecarAreGone() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val suffix = UUID.randomUUID().toString()
        val preferencesName = "phoenix-key-wipe-guard-$suffix"
        val alias = "phoenix-key-wipe-guard-$suffix"
        val databaseName = "phoenix-key-wipe-guard-$suffix.db"
        val preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        val backend = DatabaseKeyStoreBackend(preferencesName, alias, databaseName)
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val database = context.getDatabasePath(databaseName)
        val wal = java.io.File(database.path + "-wal")

        try {
            backend.getOrCreatePassphrase(context).fill(0)
            database.parentFile?.mkdirs()
            database.writeText("database placeholder")
            val databaseFailure = runCatching { backend.destroyForFullWipe(context) }.exceptionOrNull()
            assertTrue(databaseFailure is IllegalStateException)
            keyStore.load(null)
            assertTrue(keyStore.containsAlias(alias))
            assertTrue(preferences.contains("wrapped_db_key"))

            database.delete()
            wal.writeText("sidecar placeholder")
            val sidecarFailure = runCatching { backend.destroyForFullWipe(context) }.exceptionOrNull()
            assertTrue(sidecarFailure is IllegalStateException)
            keyStore.load(null)
            assertTrue(keyStore.containsAlias(alias))
            assertTrue(preferences.contains("wrapped_db_key"))

            wal.delete()
            backend.destroyForFullWipe(context)
            keyStore.load(null)
            assertFalse(keyStore.containsAlias(alias))
            assertTrue(preferences.all.isEmpty())
        } finally {
            database.delete()
            wal.delete()
            preferences.edit().clear().commit()
            keyStore.load(null)
            if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun corruptedWrappedKeyFailsClosedInsteadOfGeneratingAReplacement() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val suffix = UUID.randomUUID().toString()
        val preferencesName = "phoenix-key-test-$suffix"
        val alias = "phoenix-key-test-$suffix"
        val databaseName = "phoenix-key-test-$suffix.db"
        val preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        val backend = DatabaseKeyStoreBackend(preferencesName, alias, databaseName)

        try {
            val passphrase = backend.getOrCreatePassphrase(context)
            passphrase.fill(0)
            assertTrue(preferences.edit().putString("wrapped_db_key", "corrupted-ciphertext").commit())

            val failure = runCatching { backend.getOrCreatePassphrase(context) }.exceptionOrNull()

            assertTrue(failure is DatabaseKeyUnavailableException)
            assertEquals("corrupted-ciphertext", preferences.getString("wrapped_db_key", null))
            assertFalse("A failed key unlock must not create a replacement database.", context.getDatabasePath(databaseName).exists())
        } finally {
            preferences.edit().clear().commit()
            KeyStore.getInstance("AndroidKeyStore").apply {
                load(null)
                deleteEntry(alias)
            }
            context.deleteDatabase(databaseName)
        }
    }
}
