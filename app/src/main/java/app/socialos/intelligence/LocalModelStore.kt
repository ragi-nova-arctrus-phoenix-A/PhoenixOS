package app.socialos.intelligence

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.os.StatFs
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Explains model formats supported by the current on-device inference runtime. */
internal object ModelImportFormatPolicy {
    fun validateDisplayName(displayName: String?) {
        val name = displayName.orEmpty().trim().lowercase()
        when {
            name.endsWith(".litertlm") -> return
            name.endsWith(".gguf") -> throw IOException(
                "This is a GGUF model. PhoenixOS currently uses LiteRT-LM and cannot load GGUF files. " +
                    "Choose a compatible .litertlm model instead. Your GGUF file has not been copied."
            )
            name.endsWith(".safetensors") -> throw IOException(
                "This is a Safetensors model, not a LiteRT-LM bundle. PhoenixOS currently accepts .litertlm files only."
            )
            else -> throw IOException(
                "Unsupported model format. PhoenixOS currently accepts LiteRT-LM files ending in .litertlm only."
            )
        }
    }
}

/** Throttles progress callbacks so large imports do not flood the UI thread. */
internal object ModelImportProgressPolicy {
    const val REPORT_INTERVAL_BYTES = 4L * 1024L * 1024L

    fun shouldReport(copiedBytes: Long, lastReportedBytes: Long): Boolean =
        copiedBytes >= lastReportedBytes &&
            copiedBytes - lastReportedBytes >= REPORT_INTERVAL_BYTES
}

/** Keeps a minimum amount of free storage available throughout a model import. */
internal object ModelImportStoragePolicy {
    const val REQUIRED_RESERVE_BYTES = 64L * 1024L * 1024L

    fun canStart(availableBytes: Long, advertisedModelBytes: Long?): Boolean {
        if (availableBytes < REQUIRED_RESERVE_BYTES) return false
        if (advertisedModelBytes != null && advertisedModelBytes < 0L) return false
        return advertisedModelBytes == null ||
            advertisedModelBytes <= availableBytes - REQUIRED_RESERVE_BYTES
    }

    fun hasReserve(availableBytes: Long): Boolean =
        availableBytes >= REQUIRED_RESERVE_BYTES
}

/** Validates the actual streamed size, not only provider-supplied metadata. */
internal object ModelImportSizePolicy {
    const val MAX_MODEL_BYTES = 2L * 1024L * 1024L * 1024L
    const val MIN_MODEL_BYTES = 1024L * 1024L

    fun validate(copiedBytes: Long, advertisedBytes: Long?) {
        if (copiedBytes !in MIN_MODEL_BYTES..MAX_MODEL_BYTES) {
            throw IOException("The selected model must be between 1 MB and 2 GB.")
        }
        if (advertisedBytes != null && copiedBytes != advertisedBytes) {
            throw IOException("The selected model changed or was truncated during import. Please select it again.")
        }
    }
}

/** Imports a user-selected model into app-private storage. No network access. */
object LocalModelStore {
    private val importMutex = Mutex()
    private const val MAX_MODEL_BYTES = ModelImportSizePolicy.MAX_MODEL_BYTES
    private const val MIN_MODEL_BYTES = ModelImportSizePolicy.MIN_MODEL_BYTES
    private const val MODEL_FILE_NAME = "phoenix-local-model.litertlm"

    fun canImportAtAvailableStorage(availableBytes: Long): Boolean =
        ModelImportStoragePolicy.canStart(availableBytes, MIN_MODEL_BYTES)

    fun availableStorageBytes(context: Context): Long? {
        val directory = modelDirectory(context)
        val statsPath = if (directory.exists()) directory.absolutePath
        else directory.parentFile?.absolutePath ?: context.filesDir.absolutePath
        return try {
            StatFs(statsPath).availableBytes
        } catch (_: Exception) {
            null
        }
    }

    fun importedModel(context: Context): File? {
        val directory = modelDirectory(context)
        val target = directory.resolve(MODEL_FILE_NAME)
        if (importMutex.tryLock()) {
            try {
                ignoreOrdinaryCleanupFailure { ModelFileReplacement.recover(target) }
                directory.resolve("$MODEL_FILE_NAME.importing").delete()
            } finally {
                importMutex.unlock()
            }
        }
        return target.takeIf { it.isFile && it.length() >= MIN_MODEL_BYTES }
    }

    suspend fun importModel(
        context: Context,
        uri: Uri,
        onProgress: (suspend (copiedBytes: Long, totalBytes: Long?) -> Unit)? = null
    ): File = withContext(Dispatchers.IO) {
        importMutex.withLock {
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

            ModelImportFormatPolicy.validateDisplayName(displayName)
            require(advertisedSize == null || advertisedSize!! in MIN_MODEL_BYTES..MAX_MODEL_BYTES) {
                "The selected model must be between 1 MB and 2 GB."
            }

            val directory = modelDirectory(context)
            if (!directory.exists() && !directory.mkdirs()) throw IOException("Could not create the private model folder.")
            val availableBytes = StatFs(directory.absolutePath).availableBytes
            if (!ModelImportStoragePolicy.canStart(availableBytes, advertisedSize)) {
                throw IOException("There isn't enough free space to import this model while preserving the 64 MB safety reserve.")
            }

            val temporary = File(directory, "$MODEL_FILE_NAME.importing")
            val target = File(directory, MODEL_FILE_NAME)
            try {
                val input = resolver.openInputStream(uri) ?: throw IOException("Couldn't open the selected model file.")
                var copied = 0L
                var lastReportedProgress = 0L
                input.use { source ->
                    FileOutputStream(temporary).buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = source.read(buffer)
                            if (count < 0) break
                            if (count == 0) continue
                            copied += count
                            if (copied > MAX_MODEL_BYTES) throw IOException("The model is larger than the 2 GB import limit.")
                            output.write(buffer, 0, count)
                            if (ModelImportProgressPolicy.shouldReport(copied, lastReportedProgress)) {
                                if (!ModelImportStoragePolicy.hasReserve(StatFs(directory.absolutePath).availableBytes)) {
                                    throw IOException("Import stopped because free storage fell below the 64 MB safety reserve.")
                                }
                                onProgress?.invoke(copied, advertisedSize)
                                lastReportedProgress = copied
                            }
                        }
                    }
                }
                ModelImportSizePolicy.validate(copied, advertisedSize)
                if (!temporary.isFile || temporary.length() != copied) {
                    throw IOException("The imported model could not be verified after copying.")
                }
                if (copied > lastReportedProgress) {
                    onProgress?.invoke(copied, advertisedSize)
                }
                currentCoroutineContext().ensureActive()
                if (!ModelImportStoragePolicy.hasReserve(StatFs(directory.absolutePath).availableBytes)) {
                    throw IOException("Import stopped because free storage fell below the 64 MB safety reserve.")
                }
                ModelFileReplacement.replace(temporary, target)
                target
            } catch (failure: Throwable) {
                // Also remove the staged file on native/JVM allocation failures, then rethrow.
                ignoreOrdinaryCleanupFailure { temporary.delete() }
                throw failure
            }
        }
    }

    fun removeImportedModel(context: Context): Boolean {
        if (!importMutex.tryLock()) return false
        try {
            val directory = modelDirectory(context)
            var removed = true
            listOf(
                directory.resolve(MODEL_FILE_NAME),
                directory.resolve("$MODEL_FILE_NAME.importing"),
                directory.resolve("$MODEL_FILE_NAME.previous")
            ).forEach { file ->
                if (file.exists() && !file.delete()) removed = false
            }
            return removed
        } finally {
            importMutex.unlock()
        }
    }

    private fun modelDirectory(context: Context): File =
        context.getExternalFilesDir("models") ?: File(context.filesDir, "models")
}
