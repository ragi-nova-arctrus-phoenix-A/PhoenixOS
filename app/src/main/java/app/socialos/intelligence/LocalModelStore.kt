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

/** Resolves supported import formats without pretending that extensions prove model compatibility. */
internal object ModelImportFormatPolicy {
    fun resolve(displayName: String?): LocalModelFormat {
        val fileName = displayName.orEmpty().trim()
        return when (LocalModelFormat.fromFile(File(fileName))) {
            LocalModelFormat.LITERT_LM -> LocalModelFormat.LITERT_LM
            LocalModelFormat.GGUF -> LocalModelFormat.GGUF
            LocalModelFormat.SAFETENSORS -> throw IOException(
                "Safetensors is not a directly loadable mobile runtime file. Convert it to .litertlm or use a compatible .gguf model."
            )
            else -> throw IOException(
                "Unsupported model format. PhoenixOS accepts .litertlm and .gguf model files only."
            )
        }
    }

    fun validateDisplayName(displayName: String?) {
        resolve(displayName)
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

/**
 * Keeps one user-selected model per supported runtime in app-private storage.
 * LiteRT-LM retains its historical filename so existing installs can continue
 * using their already-imported model after the storage upgrade.
 */
object LocalModelStore {
    private val importMutex = Mutex()
    private const val LITERT_MODEL_FILE_NAME = "phoenix-local-model.litertlm"
    private const val GGUF_MODEL_FILE_NAME = "phoenix-local-model.gguf"
    private const val MAX_MODEL_BYTES = ModelImportSizePolicy.MAX_MODEL_BYTES
    private const val MIN_MODEL_BYTES = ModelImportSizePolicy.MIN_MODEL_BYTES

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

    /** Backwards-compatible default: the previous Settings screen selected LiteRT-LM. */
    fun importedModel(context: Context): File? =
        importedModel(context, LocalModelFormat.LITERT_LM)

    fun importedModel(context: Context, format: LocalModelFormat): File? {
        val fileName = modelFileName(format) ?: return null
        val directory = modelDirectory(context)
        val target = directory.resolve(fileName)
        if (importMutex.tryLock()) {
            try {
                ignoreOrdinaryCleanupFailure { ModelFileReplacement.recover(target) }
                directory.resolve("$fileName.importing").delete()
            } finally {
                importMutex.unlock()
            }
        }
        return target.takeIf { it.isFile && it.length() >= MIN_MODEL_BYTES }
    }

    fun importedModels(context: Context): List<File> =
        listOfNotNull(
            importedModel(context, LocalModelFormat.LITERT_LM),
            importedModel(context, LocalModelFormat.GGUF)
        )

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

            val format = ModelImportFormatPolicy.resolve(displayName)
            val targetName = modelFileName(format)
                ?: throw IOException("The selected model format is not supported.")
            require(advertisedSize == null || advertisedSize!! in MIN_MODEL_BYTES..MAX_MODEL_BYTES) {
                "The selected model must be between 1 MB and 2 GB."
            }

            val directory = modelDirectory(context)
            if (!directory.exists() && !directory.mkdirs()) throw IOException("Could not create the private model folder.")
            val availableBytes = StatFs(directory.absolutePath).availableBytes
            if (!ModelImportStoragePolicy.canStart(availableBytes, advertisedSize)) {
                throw IOException("There isn't enough free space to import this model while preserving the 64 MB safety reserve.")
            }

            val temporary = File(directory, "$targetName.importing")
            val target = File(directory, targetName)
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

                if (format == LocalModelFormat.GGUF && !GgufFileHeaderValidator.isSupportedHeader(temporary)) {
                    throw IOException("The selected file does not contain a supported GGUF header. The previous model was kept.")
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

    /** Backwards-compatible default: remove only the LiteRT-LM model. */
    fun removeImportedModel(context: Context): Boolean =
        removeImportedModel(context, LocalModelFormat.LITERT_LM)

    fun removeImportedModel(context: Context, format: LocalModelFormat): Boolean {
        val fileName = modelFileName(format) ?: return false
        if (!importMutex.tryLock()) return false
        try {
            val directory = modelDirectory(context)
            var removed = true
            listOf(
                directory.resolve(fileName),
                directory.resolve("$fileName.importing"),
                directory.resolve("$fileName.previous")
            ).forEach { file ->
                if (file.exists() && !file.delete()) removed = false
            }
            return removed
        } finally {
            importMutex.unlock()
        }
    }

    /** Removes both supported local model slots and their interrupted-import recovery files. */
    fun removeAllImportedModels(context: Context): Boolean {
        val liteRtRemoved = removeImportedModel(context, LocalModelFormat.LITERT_LM)
        val ggufRemoved = removeImportedModel(context, LocalModelFormat.GGUF)
        return liteRtRemoved && ggufRemoved
    }

    private fun modelFileName(format: LocalModelFormat): String? = when (format) {
        LocalModelFormat.LITERT_LM -> LITERT_MODEL_FILE_NAME
        LocalModelFormat.GGUF -> GGUF_MODEL_FILE_NAME
        else -> null
    }

    private fun modelDirectory(context: Context): File =
        context.getExternalFilesDir("models") ?: File(context.filesDir, "models")
}
