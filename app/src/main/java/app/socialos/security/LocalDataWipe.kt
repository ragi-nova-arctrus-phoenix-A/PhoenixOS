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
            LocalDatabase.closeForMaintenance()
            val databaseFile = context.getDatabasePath(DATABASE_NAME)
            val deleted = context.deleteDatabase(DATABASE_NAME)
            val databaseSidecars = listOf(
                databaseFile,
                File(databaseFile.path + "-wal"),
                File(databaseFile.path + "-shm"),
                File(databaseFile.path + "-journal")
            )
            check((deleted || databaseSidecars.none(File::exists)) && databaseSidecars.none(File::exists)) {
                "PhoenixOS could not safely remove every encrypted database file. The database key was retained."
            }

            // Key deletion is deliberately after database/sidecar deletion. If file removal
            // fails, the archive remains recoverable with its existing key.
            DatabaseKeyStore.deleteAfterDatabaseRemoval(context)
            TemporaryMediaCacheCleanup.deleteAllOwnedTemporaryFiles(context.cacheDir)
        }
    }
}
