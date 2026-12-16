package app.socialos.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DatabaseKeyStoreWipeTest {
    @Test fun removesWrappedKeyAndKeystoreAliasOnlyAfterDatabaseFilesAreGone() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val suffix = UUID.randomUUID().toString()
        val databaseName = "wipe-$suffix.db"
        val backend = DatabaseKeyStoreBackend("wipe-prefs-$suffix", "wipe-key-$suffix", databaseName)
        val first = backend.getOrCreatePassphrase(context)
        val database = context.getDatabasePath(databaseName)
        database.parentFile?.mkdirs()
        database.writeText("test database placeholder")

        try {
            assertThrows(IllegalStateException::class.java) {
                backend.deleteAfterDatabaseRemoval(context)
            }
            val stillAvailable = backend.getOrCreatePassphrase(context)
            assertTrueBytesEqual(first, stillAvailable)
            stillAvailable.fill(0)

            check(context.deleteDatabase(databaseName) || !database.exists())
            backend.deleteAfterDatabaseRemoval(context)
            val keyStore = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            assertFalse(keyStore.containsAlias("wipe-key-$suffix"))
            val replacement = backend.getOrCreatePassphrase(context)
            assertNotEquals(first.toList(), replacement.toList())
            replacement.fill(0)
        } finally {
            first.fill(0)
            context.deleteDatabase(databaseName)
            runCatching { backend.deleteAfterDatabaseRemoval(context) }
        }
    }

    private fun assertTrueBytesEqual(expected: ByteArray, actual: ByteArray) {
        org.junit.Assert.assertArrayEquals(expected, actual)
    }
}
