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
    fun validateForLocalUse(): Boolean =
        modelId.isNotBlank() &&
            engineId.isNotBlank() &&
            modelDirectory.isDirectory &&
            modelDirectory.canonicalPath.startsWith(modelDirectory.parentFile?.canonicalPath.orEmpty()) &&
            !requiresNetwork
}

/**
 * Registry intentionally has no implicit provider. Audio stays metadata-only until
 * a compatible offline recognizer and user-selected model are installed.
 */
object OfflineSpeechRecognizerRegistry {
    @Volatile
    private var recognizer: OfflineSpeechRecognizer? = null

    fun current(): OfflineSpeechRecognizer? = recognizer

    fun register(provider: OfflineSpeechRecognizer) {
        require(provider.engineId.isNotBlank() && provider.modelId.isNotBlank())
        recognizer = provider
    }

    fun clear() {
        recognizer = null
    }
}
