package app.socialos.security

import android.content.Context
import app.socialos.media.TemporaryMediaCacheCleanup
import java.io.File

/**
 * Permanently erases the encrypted conversation archive and its wrapping key.
 * The caller must authenticate the device owner before invoking this operation.
 */
object LocalDataWipe {
    private const val DATABASE_NAME = "phoenixos.db"

    suspend fun eraseAllConversationData(context: Context) {
        DatabaseAccess.scope.withMaintenance {
            // Remove temporary copies first. If cache cleanup fails, the encrypted
            // archive and its key remain intact.
            TemporaryMediaCacheCleanup.deleteAllOwnedTemporaryFiles(context.cacheDir)
            LocalDatabase.closeForMaintenance()
            val databaseFile = context.getDatabasePath(DATABASE_NAME)
            context.deleteDatabase(DATABASE_NAME)
            val databaseSidecars = listOf(
                databaseFile,
                File(databaseFile.path + "-wal"),
                File(databaseFile.path + "-shm"),
                File(databaseFile.path + "-journal")
            )
            check(databaseSidecars.none { it.exists() }) {
                "PhoenixOS could not safely remove every encrypted database file. The database key was retained."
            }

            // Key deletion is deliberately after database/sidecar deletion. If file removal
            // fails, the archive remains recoverable with its existing key.
            DatabaseKeyStore.deleteAfterDatabaseRemoval(context)
        }
    }
}
