package app.socialos.intelligence

import android.content.Context
import java.io.Closeable
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow

/**
 * Runtime contract shared by model backends. UI and conversation features should
 * depend on this contract rather than a specific inference library.
 */
interface LocalModelRuntimeAdapter : Closeable {
    val state: StateFlow<LocalModelState>
    suspend fun load(modelFile: File)
    suspend fun generate(prompt: String)
    /** Generates with a temporary conversation without changing the interactive chat history. */
    suspend fun generateIsolated(prompt: String): String
    suspend fun unload()
    suspend fun resetConversation()
}

enum class LocalModelFormat(val extensions: Set<String>) {
    LITERT_LM(setOf("litertlm")),
    GGUF(setOf("gguf")),
    SAFETENSORS(setOf("safetensors")),
    UNKNOWN(emptySet());

    companion object {
        fun fromFile(file: File): LocalModelFormat {
            val extension = file.extension.lowercase(Locale.ROOT)
            return entries.firstOrNull { it.extensions.contains(extension) } ?: UNKNOWN
        }
    }
}

data class LocalModelFileInfo(
    val fileName: String,
    val format: LocalModelFormat,
    val sizeBytes: Long,
    val compatible: Boolean,
    val explanation: String
)

/** A backend knows which model files it can inspect and which runtime it creates. */
interface LocalModelProvider {
    val id: String
    val displayName: String
    val format: LocalModelFormat
    fun inspect(file: File): LocalModelFileInfo
    fun createRuntime(context: Context): LocalModelRuntimeAdapter
}

/**
 * Central model-provider registry. Only LiteRT-LM is currently implemented;
 * other formats are identified explicitly but are not falsely advertised as loadable.
 */
object LocalModelProviderRegistry {
    private val providers: List<LocalModelProvider> = listOf(LiteRtLmModelProvider)

    fun availableProviders(): List<LocalModelProvider> = providers

    fun inspect(file: File): LocalModelFileInfo {
        val format = LocalModelFormat.fromFile(file)
        val provider = providers.firstOrNull { it.format == format }
        return provider?.inspect(file) ?: LocalModelFileInfo(
            fileName = file.name,
            format = format,
            sizeBytes = file.length(),
            compatible = false,
            explanation = when (format) {
                LocalModelFormat.GGUF -> "GGUF is recognised but this build has no GGUF runtime adapter."
                LocalModelFormat.SAFETENSORS -> "Safetensors is recognised but must be converted for a supported on-device runtime."
                else -> "This model file format is not recognised by PhoenixOS."
            }
        )
    }

    fun providerFor(file: File): LocalModelProvider? =
        providers.firstOrNull { it.format == LocalModelFormat.fromFile(file) && it.inspect(file).compatible }

    fun createRuntime(context: Context, providerId: String): LocalModelRuntimeAdapter {
        val provider = providers.firstOrNull { it.id == providerId }
            ?: throw IllegalArgumentException("No installed local model provider matches '$providerId'.")
        return provider.createRuntime(context.applicationContext)
    }
}

private object LiteRtLmModelProvider : LocalModelProvider {
    override val id = "google-litert-lm"
    override val displayName = "LiteRT-LM"
    override val format = LocalModelFormat.LITERT_LM

    override fun inspect(file: File): LocalModelFileInfo {
        val size = file.length()
        val valid = file.isFile && file.extension.equals("litertlm", ignoreCase = true) &&
            size in (1024L * 1024L)..(2L * 1024L * 1024L * 1024L)
        return LocalModelFileInfo(
            fileName = file.name,
            format = format,
            sizeBytes = size,
            compatible = valid,
            explanation = if (valid) "File type and size are accepted. Model architecture and runtime compatibility are confirmed during loading."
            else "Choose a .litertlm file between 1 MB and 2 GB."
        )
    }

    override fun createRuntime(context: Context): LocalModelRuntimeAdapter = LocalModelRuntime(context)
}
