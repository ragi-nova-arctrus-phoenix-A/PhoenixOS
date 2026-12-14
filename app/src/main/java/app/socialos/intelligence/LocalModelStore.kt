package app.socialos.intelligence

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.os.StatFs
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Imports a user-selected model into app-private storage. No network access. */
object LocalModelStore {
    private const val MAX_MODEL_BYTES = 2L * 1024L * 1024L * 1024L
    private const val MIN_MODEL_BYTES = 1024L * 1024L
    private const val STORAGE_RESERVE_BYTES = 64L * 1024L * 1024L
    private const val MODEL_FILE_NAME = "phoenix-local-model.litertlm"

    fun importedModel(context: Context): File? =
        modelDirectory(context).resolve(MODEL_FILE_NAME).takeIf { it.isFile && it.length() >= MIN_MODEL_BYTES }

    suspend fun importModel(context: Context, uri: Uri): File = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var displayName: String? = null
        var advertisedSize: Long? = null
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0) displayName = cursor.getString(nameIndex)
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex).takeIf { it >= 0L }?.let { advertisedSize = it }
                }
            }

        require(displayName.orEmpty().endsWith(".litertlm", ignoreCase = true)) {
            "Choose a LiteRT-LM model file ending in .litertlm."
        }
        require(advertisedSize == null || advertisedSize!! in MIN_MODEL_BYTES..MAX_MODEL_BYTES) {
            "The selected model must be between 1 MB and 2 GB."
        }

        val directory = modelDirectory(context)
        if (!directory.exists() && !directory.mkdirs()) throw IOException("Could not create the private model folder.")
        val availableBytes = StatFs(directory.absolutePath).availableBytes
        if (advertisedSize != null && availableBytes < advertisedSize!! + STORAGE_RESERVE_BYTES) {
            throw IOException("There isn't enough free space to import this model safely.")
        }

        val temporary = File(directory, "$MODEL_FILE_NAME.importing")
        val target = File(directory, MODEL_FILE_NAME)
        try {
            val input = resolver.openInputStream(uri) ?: throw IOException("Couldn't open the selected model file.")
            var copied = 0L
            input.use { source ->
                FileOutputStream(temporary).buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        copied += count
                        if (copied > MAX_MODEL_BYTES) throw IOException("The model is larger than the 2 GB import limit.")
                        if (copied + STORAGE_RESERVE_BYTES > availableBytes) {
                            throw IOException("Import stopped to preserve free device storage.")
                        }
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (copied < MIN_MODEL_BYTES) throw IOException("The selected file is too small to be a valid model.")
            replaceModelSafely(temporary, target)
            target
        } catch (e: Exception) {
            temporary.delete()
            throw e
        }
    }

    /**
     * Replaces an existing model without deleting the last good copy first.
     * If installing the new file fails, the previous model is restored.
     */
    private fun replaceModelSafely(temporary: File, target: File) {
        val backup = File(target.parentFile, "$MODEL_FILE_NAME.previous")
        if (backup.exists() && !backup.delete()) {
            throw IOException("Couldn't clear the previous model's temporary backup.")
        }

        if (!target.exists()) {
            try {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Exception) {
                if (!temporary.renameTo(target)) {
                    throw IOException("Couldn't finish saving the model.")
                }
            }
            return
        }

        try {
            Files.move(target.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (error: Exception) {
            throw IOException("Couldn't protect the currently stored model before replacement.", error)
        }

        try {
            try {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Exception) {
                if (!temporary.renameTo(target)) {
                    throw IOException("Couldn't finish saving the new model.")
                }
            }
        } catch (installError: Exception) {
            try {
                Files.move(backup.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } catch (restoreError: Exception) {
                installError.addSuppressed(restoreError)
                throw IOException(
                    "The new model couldn't be installed and the previous model needs manual recovery from its backup.",
                    installError
                )
            }
            throw installError
        }

        if (backup.exists() && !backup.delete()) {
            // The new model is already installed; a stale backup is harmless and can be
            // cleaned up on the next successful import.
        }
    }

    fun removeImportedModel(context: Context): Boolean {
        val directory = modelDirectory(context)
        return !directory.resolve(MODEL_FILE_NAME).exists() || directory.resolve(MODEL_FILE_NAME).delete()
    }

    private fun modelDirectory(context: Context): File =
        context.getExternalFilesDir("models") ?: File(context.filesDir, "models")
}
