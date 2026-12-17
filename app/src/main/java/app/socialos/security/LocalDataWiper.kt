package app.socialos.security

import android.content.Context
import java.io.File
import app.socialos.intelligence.LocalModelRuntimeAdapter
import app.socialos.intelligence.LocalModelStore
import app.socialos.media.LocalSpeechModelManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Coordinates a destructive, exclusive wipe of PhoenixOS-owned local user data. */
object LocalDataWiper {
    suspend fun wipe(context: Context, runtime: LocalModelRuntimeAdapter) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        runtime.unload()
        check(LocalModelStore.removeImportedModel(app)) {
            "PhoenixOS could not remove the imported language model. The encrypted archive has not been touched."
        }
        LocalSpeechModelManager.removeModel(app)
        listOf("phoenixos_ui", "phoenixos_ai", "phoenix_local_speech")
            .forEach { name ->
                check(app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()) {
                    "PhoenixOS could not clear one of its local preference stores; the encrypted archive has not been touched."
                }
            }
        app.cacheDir.listFiles()?.forEach { file ->
            check(!file.exists() || file.deleteRecursively()) {
                "PhoenixOS could not remove all app-owned temporary processing files; the encrypted archive has not been touched."
            }
        }
        DatabaseAccess.scope.withMaintenance {
            LocalDatabase.closeForMaintenance()
            val database = app.getDatabasePath(LocalDatabase.DATABASE_NAME)
            val files = listOf(
                database,
                File(database.path + "-wal"),
                File(database.path + "-shm"),
                File(database.path + "-journal")
            )
            files.forEach { file ->
                check(!file.exists() || file.delete()) {
                    "PhoenixOS could not remove every encrypted database file. The database key has been preserved."
                }
            }
        }
        DatabaseKeyStore.destroyForFullWipe(app)
        WipePassword.clear(app)
    }
}
