package app.socialos.intelligence

import android.content.Context
import java.io.Closeable
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicReference

/** Holds the router's active generation job so cancellation never needs the operation mutex. */
internal class ActiveGenerationCancellation {
    private val activeJob = AtomicReference<Job?>(null)

    fun attach(job: Job?) {
        activeJob.set(job)
    }

    fun clear(job: Job?) {
        activeJob.compareAndSet(job, null)
    }

    fun cancel() {
        activeJob.get()?.cancel(
            CancellationException("The active local generation was cancelled for a model/runtime change.")
        )
    }
}

/** UI and conversation features depend on this contract, never on a backend API. */
interface LocalModelRuntimeAdapter : Closeable {
    val state: StateFlow<LocalModelState>
    suspend fun load(modelFile: File)
    suspend fun generate(prompt: String)
    /** One-shot inference that must not alter interactive chat history. */
    suspend fun generateIsolated(prompt: String): String {
        throw UnsupportedOperationException("This local model engine does not support isolated background analysis.")
    }
    /** Cancels an in-flight generation without waiting for the runtime's operation lock. */
    fun cancelGeneration() {}
    suspend fun unload()
    suspend fun resetConversation()
}

enum class LocalModelFormat(val extension: String) {
    LITERT_LM("litertlm"),
    GGUF("gguf"),
    SAFETENSORS("safetensors"),
    UNKNOWN("");

    companion object {
        fun fromFile(file: File): LocalModelFormat {
            val extension = file.extension.lowercase(Locale.ROOT)
            return entries.firstOrNull { it.extension == extension && extension.isNotBlank() } ?: UNKNOWN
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

object LocalModelProviderRegistry {
    private val providers: List<LocalModelProvider> = listOf(
        LiteRtLmModelProvider,
        GgufLlamaModelProvider
    )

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
                LocalModelFormat.SAFETENSORS -> "Safetensors must be converted to a supported on-device model format."
                else -> "This model file format is not recognised by PhoenixOS."
            }
        )
    }

    fun providerFor(file: File): LocalModelProvider? =
        providers.firstOrNull { it.format == LocalModelFormat.fromFile(file) && it.inspect(file).compatible }

    fun createRuntime(context: Context): LocalModelRuntimeAdapter =
        RoutingLocalModelRuntime(context.applicationContext)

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
            explanation = if (valid) {
                "LiteRT-LM file type and size are accepted. Model architecture and runtime compatibility are confirmed during loading."
            } else {
                "Choose a .litertlm file between 1 MB and 2 GB."
            }
        )
    }

    override fun createRuntime(context: Context): LocalModelRuntimeAdapter = LocalModelRuntime(context)
}

private object GgufLlamaModelProvider : LocalModelProvider {
    override val id = "llama-cpp-gguf"
    override val displayName = "GGUF · llama.cpp"
    override val format = LocalModelFormat.GGUF

    override fun inspect(file: File): LocalModelFileInfo {
        val size = file.length()
        val sizeValid = size in (1024L * 1024L)..(2L * 1024L * 1024L * 1024L)
        val header = if (file.isFile && sizeValid) GgufFileHeaderValidator.read(file) else null
        val valid = header != null
        return LocalModelFileInfo(
            fileName = file.name,
            format = format,
            sizeBytes = size,
            compatible = valid,
            explanation = when {
                !file.isFile -> "Choose a local GGUF model file."
                !sizeValid -> "Choose a .gguf model between 1 MB and 2 GB."
                header == null -> "The GGUF header is invalid, truncated or uses an unsupported version. The file has not been loaded."
                else -> "GGUF header accepted (v${header.version}, ${header.tensorCount} tensors). Architecture and quantisation are checked by llama.cpp when loading."
            }
        )
    }

    override fun createRuntime(context: Context): LocalModelRuntimeAdapter = GgufNativeRuntime(context)
}

/**
 * Routes both model formats through one chat contract. Runtime instances are
 * reused per provider; switching unloads the previous model before loading the
 * next one, and only one provider may be active at a time.
 */
private class RoutingLocalModelRuntime(context: Context) : LocalModelRuntimeAdapter {
    private val appContext = context.applicationContext
    private val runtimes = linkedMapOf<String, LocalModelRuntimeAdapter>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow(LocalModelState())
    private val generationCancellation = ActiveGenerationCancellation()
    private var activeProviderId: String? = null
    @Volatile private var activeRuntime: LocalModelRuntimeAdapter? = null
    private var stateCollection: kotlinx.coroutines.Job? = null
    private var closed = false

    override val state: StateFlow<LocalModelState> = mutableState.asStateFlow()

    override suspend fun load(modelFile: File) {
        // Cancel before taking the router mutex: generate() holds it while collecting
        // tokens, so waiting for the lock first would make provider switching wait
        // for the entire response instead of allowing a safe early unload.
        cancelGeneration()
        mutex.withLock {
            check(!closed) { "The local model router is closed." }
            val provider = LocalModelProviderRegistry.providerFor(modelFile)
                ?: throw IllegalArgumentException(LocalModelProviderRegistry.inspect(modelFile).explanation)

            if (activeProviderId != provider.id) {
                activeRuntime?.unload()
                stateCollection?.cancel()
                val runtime = runtimes.getOrPut(provider.id) { provider.createRuntime(appContext) }
                activeProviderId = provider.id
                activeRuntime = runtime
                stateCollection = scope.launch {
                    runtime.state.collect { mutableState.value = it }
                }
            }
            activeRuntime!!.load(modelFile)
        }
    }

    override suspend fun generate(prompt: String) {
        val generationJob = currentCoroutineContext()[Job]
        generationCancellation.attach(generationJob)
        try {
            mutex.withLock {
                check(!closed) { "The local model router is closed." }
                val runtime = activeRuntime ?: throw IllegalStateException("Load a local model before generating a response.")
                runtime.generate(prompt)
            }
        } finally {
            generationCancellation.clear(generationJob)
        }
    }

    override suspend fun generateIsolated(prompt: String): String {
        val generationJob = currentCoroutineContext()[Job]
        generationCancellation.attach(generationJob)
        try {
            return mutex.withLock {
                check(!closed) { "The local model router is closed." }
                val runtime = activeRuntime
                    ?: throw IllegalStateException("Load a local model before analysing linked conversations.")
                runtime.generateIsolated(prompt)
            }
        } finally {
            generationCancellation.clear(generationJob)
        }
    }

    override fun cancelGeneration() {
        generationCancellation.cancel()
        activeRuntime?.cancelGeneration()
    }

    override suspend fun unload() {
        cancelGeneration()
        mutex.withLock {
            check(!closed) { "The local model router is closed." }
            val runtime = activeRuntime ?: return@withLock
            runtime.unload()
            mutableState.value = runtime.state.value
        }
    }

    override suspend fun resetConversation() = mutex.withLock {
        check(!closed) { "The local model router is closed." }
        val runtime = activeRuntime ?: throw IllegalStateException("Load a local model before resetting the conversation.")
        runtime.resetConversation()
    }

    override fun close() {
        if (closed) return
        cancelGeneration()
        closed = true
        stateCollection?.cancel()
        runtimes.values.forEach { it.close() }
        runtimes.clear()
        activeRuntime = null
        activeProviderId = null
        mutableState.value = LocalModelState()
        scope.cancel()
    }
}