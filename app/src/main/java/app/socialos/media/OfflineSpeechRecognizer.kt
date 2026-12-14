package app.socialos.media

import java.io.File

/** Model-agnostic offline speech recognition contract. Implementations must never use a network. */
interface OfflineSpeechRecognizer {
    val engineId: String
    val modelId: String
    val supportedLanguages: Set<String>
    suspend fun transcribe(samples: FloatArray, sampleRate: Int, language: String?): String
}

/** User-installed local model metadata; model bytes are not bundled or downloaded by PhoenixOS. */
data class OfflineSpeechModel(
    val modelId: String,
    val displayName: String,
    val engineId: String,
    val modelDirectory: File,
    val languages: Set<String>,
    val estimatedBytes: Long?,
    val quantization: String?,
    val requiresNetwork: Boolean = false
) {
    /**
     * A model pack must live below the app's dedicated model root. Canonical-path
     * checks prevent path-prefix tricks and symlinks escaping that root.
     */
    fun validateForLocalUse(allowedRoot: File): Boolean = runCatching {
        if (modelId.isBlank() || displayName.isBlank() || engineId.isBlank() || requiresNetwork) {
            return@runCatching false
        }
        if (!allowedRoot.isDirectory || !modelDirectory.isDirectory) return@runCatching false
        val root = allowedRoot.canonicalFile
        val model = modelDirectory.canonicalFile
        val rootPath = root.path.trimEnd(File.separatorChar) + File.separator
        if (!model.path.startsWith(rootPath)) return@runCatching false
        val modelPrefix = model.path.trimEnd(File.separatorChar) + File.separator
        model.walkTopDown().all { entry ->
            val canonical = entry.canonicalPath
            canonical == model.path || canonical.startsWith(modelPrefix)
        }
    }.getOrDefault(false)
}

/**
 * Registry intentionally has no implicit provider. Audio stays metadata-only until
 * a compatible offline recognizer and user-selected model are installed.
 */
object OfflineSpeechRecognizerRegistry {
    @Volatile
    private var recognizer: OfflineSpeechRecognizer? = null

    fun current(): OfflineSpeechRecognizer? = recognizer

    @Synchronized
    fun register(provider: OfflineSpeechRecognizer) {
        require(provider.engineId.isNotBlank() && provider.modelId.isNotBlank())
        recognizer = provider
    }

    @Synchronized
    fun clear() {
        recognizer = null
    }
}
