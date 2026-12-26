package app.socialos.security

import android.content.Context
import app.socialos.media.TemporaryMediaCacheCleanup
import java.io.File

/**
 * Erases only PhoenixOS conversation data. Imported originals, installed local models,
 * speech models and appearance preferences remain untouched.
 */
object LocalDataWipe {
    suspend fun eraseAllConversationData(context: Context) {
        val appContext = context.applicationContext
        DatabaseAccess.scope.withMaintenance {
            // If temporary-file cleanup fails, keep the encrypted archive and its key.
            TemporaryMediaCacheCleanup.deleteAllOwnedTemporaryFiles(appContext.cacheDir)
            LocalDatabase.closeForMaintenance()

            val databaseFile = appContext.getDatabasePath(LocalDatabase.DATABASE_NAME)
            appContext.deleteDatabase(LocalDatabase.DATABASE_NAME)
            val databaseFiles = listOf(
                databaseFile,
                File(databaseFile.path + "-wal"),
                File(databaseFile.path + "-shm"),
                File(databaseFile.path + "-journal")
            )
            check(databaseFiles.none { it.exists() }) {
                "PhoenixOS could not remove every encrypted database file. The database key was retained."
            }

            // The key store independently verifies that no database file or sidecar remains.
            DatabaseKeyStore.destroyForFullWipe(appContext)
        }
    }
}
