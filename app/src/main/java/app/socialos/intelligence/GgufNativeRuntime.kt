@file:OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)

package app.socialos.intelligence

import android.app.ActivityManager
import android.content.Context
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable

/**
 * llama.cpp GGUF backend. Native state is process-wide in the upstream Android
 * binding, so PhoenixOS serializes every operation and permits only one active
 * model/runtime at a time. The model remains in app-private storage.
 */
internal class GgufNativeRuntime(context: Context) : LocalModelRuntimeAdapter {
    private val appContext = context.applicationContext
    private val dispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutex = Mutex()
    private val closed = AtomicBoolean(false)
    private val generationGuard = LocalModelGenerationGuard()
    private val activeGenerationJob = AtomicReference<Job?>(null)
    private val maxResponseChars = 24_000
    // One shared ceiling for reasoning plus the final answer on GGUF models.
    private val maxPredictionTokens = 768

    private var libraryLoaded = false
    private var initialized = false
    private var nativeModelLoaded = false
    private var loadedFile: File? = null
    private var loadedIdentity: LocalModelFileIdentity? = null

    private val mutableState = MutableStateFlow(LocalModelState())
    override val state: StateFlow<LocalModelState> = mutableState.asStateFlow()

    override fun cancelGeneration() {
        activeGenerationJob.get()?.cancel(
            CancellationException("The GGUF generation was cancelled for a model/runtime change.")
        )
    }

    private external fun nativeInit()
    private external fun nativeLoadModel(modelPath: String): Int
    private external fun nativePrepare(): Int
    private external fun nativeProcessSystemPrompt(systemPrompt: String): Int
    private external fun nativeProcessUserPrompt(userPrompt: String, predictLength: Int): Int
    private external fun nativeGenerateNextToken(): String?
    private external fun nativeCancelGeneration()
    private external fun nativeUnloadModel()
    private external fun nativeShutdown()

    private fun ensureNativeLibraryLoaded() {
        if (!libraryLoaded) {
            System.loadLibrary("phoenix-llama")
            libraryLoaded = true
        }
    }

    private fun evaluateCurrentMemory(modelFile: File): ModelMemoryDecision {
        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        return LocalModelMemoryPolicy.evaluate(
            modelBytes = modelFile.length(),
            availableBytes = memoryInfo.availMem,
            lowMemory = memoryInfo.lowMemory,
            systemReserveBytes = maxOf(
                LocalModelMemoryPolicy.SYSTEM_RESERVE_BYTES,
                memoryInfo.totalMem / 10L
            )
        )
    }

    private fun evaluateInferenceMemory(): ModelMemoryDecision {
        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        return LocalInferenceMemoryPolicy.evaluate(
            availableBytes = memoryInfo.availMem,
            lowMemory = memoryInfo.lowMemory,
            totalMemoryBytes = memoryInfo.totalMem
        )
    }

    override suspend fun load(modelFile: File) = withContext(dispatcher) {
        mutex.withLock {
            check(!closed.get()) { "The GGUF runtime is closed." }
            require(modelFile.isFile && modelFile.extension.equals("gguf", ignoreCase = true)) {
                "Choose a valid .gguf model file."
            }
            require(modelFile.length() in (1024L * 1024L)..(2L * 1024L * 1024L * 1024L)) {
                "The GGUF model must be between 1 MB and 2 GB."
            }

            val requestedIdentity = LocalModelFileIdentity.from(modelFile)
            if (nativeModelLoaded && loadedIdentity == requestedIdentity) {
                mutableState.value = LocalModelState(ready = true, modelName = modelFile.name)
                return@withLock
            }

            val memoryDecision = evaluateCurrentMemory(modelFile)
            require(memoryDecision.accepted) { memoryDecision.explanation }

            mutableState.value = LocalModelState(loading = true, modelName = modelFile.name)
            releaseNativeModel()

            try {
                ensureNativeLibraryLoaded()
                if (!initialized) {
                    nativeInit()
                    initialized = true
                }

                currentCoroutineContext().ensureActive()
                val loadResult = nativeLoadModel(modelFile.absolutePath)
                if (loadResult != 0) {
                    throw IllegalArgumentException(
                        "llama.cpp could not load this GGUF model. Its architecture or quantisation may not be supported."
                    )
                }
                nativeModelLoaded = true

                currentCoroutineContext().ensureActive()
                val prepareResult = nativePrepare()
                if (prepareResult != 0) {
                    throw IllegalStateException("llama.cpp could not prepare the model context, batch, chat template or sampler.")
                }

                currentCoroutineContext().ensureActive()
                val promptResult = nativeProcessSystemPrompt(LocalAssistantInstruction.SYSTEM)
                if (promptResult != 0) {
                    throw IllegalStateException(
                        "The PhoenixOS system instructions do not fit this model's safe context window."
                    )
                }

                currentCoroutineContext().ensureActive()
                if (!modelFileMatchesIdentity(modelFile, requestedIdentity)) {
                    throw IllegalStateException(
                        "The imported GGUF file changed while loading. Re-import it before trying again."
                    )
                }

                loadedFile = modelFile
                loadedIdentity = requestedIdentity
                mutableState.value = LocalModelState(ready = true, modelName = modelFile.name)
            } catch (cancelled: CancellationException) {
                releaseNativeModel()
                shutdownNativeBackend()
                mutableState.value = LocalModelState()
                throw cancelled
            } catch (memoryError: OutOfMemoryError) {
                releaseNativeModel()
                shutdownNativeBackend()
                mutableState.value = LocalModelState().withModelLoadMemoryFailure(
                    "The device ran out of memory while loading this GGUF model. Try a smaller quantised model or free memory.",
                    modelFile.name
                )
            } catch (error: Exception) {
                releaseNativeModel()
                shutdownNativeBackend()
                mutableState.value = LocalModelState(
                    error = error.message ?: "The GGUF model could not be loaded.",
                    modelName = modelFile.name
                )
            } catch (error: LinkageError) {
                releaseNativeModel()
                shutdownNativeBackend()
                mutableState.value = LocalModelState(
                    error = "The GGUF native runtime could not start: ${error.message ?: "native library error"}.",
                    modelName = modelFile.name
                )
            }
        }
    }

    /**
     * Background People analysis must not contaminate the interactive GGUF chat.
     * Rebuild the system-only context before and after the one-shot inference.
     */
    override suspend fun generateIsolated(prompt: String): String {
        var response: String? = null
        var failure: Throwable? = null
        try {
            resetConversation()
            generate(prompt)
            val result = mutableState.value
            if (result.error != null) throw IllegalStateException(result.error)
            response = result.response.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("The GGUF model returned an empty isolated response.")
        } catch (error: Throwable) {
            failure = error
        } finally {
            withContext(NonCancellable) {
                try {
                    resetConversation()
                } catch (cleanupError: Throwable) {
                    try {
                        unload()
                    } catch (unloadError: Throwable) {
                        cleanupError.addSuppressed(unloadError)
                    }
                    if (failure == null) failure = cleanupError else failure?.addSuppressed(cleanupError)
                }
            }
        }
        failure?.let { throw it }
        return response ?: throw IllegalStateException("The GGUF isolated response was unavailable.")
    }

    override suspend fun generate(prompt: String) {
        check(generationGuard.tryStart()) { "A local response is already being generated." }
        try {
            withContext(dispatcher) {
                mutex.withLock {
                    check(!closed.get()) { "The GGUF runtime is closed." }
                    val modelFile = loadedFile
                    val expectedIdentity = loadedIdentity
                    if (!nativeModelLoaded || modelFile == null || expectedIdentity == null) {
                        mutableState.value = mutableState.value.copy(
                            error = "Load a GGUF model before generating a response."
                        )
                        return@withLock
                    }
                    if (!modelFileMatchesIdentity(modelFile, expectedIdentity)) {
                        releaseNativeModel()
                        mutableState.value = mutableState.value.withModelFileInvalidated(
                            "The imported GGUF file changed after loading. Reload it in Settings."
                        )
                        return@withLock
                    }

                    val memoryDecision = evaluateInferenceMemory()
                    if (!memoryDecision.accepted) {
                        mutableState.value = mutableState.value.withInferenceBlocked(
                            "GGUF inference paused to protect device memory. ${memoryDecision.explanation}"
                        )
                        return@withLock
                    }

                    val job = currentCoroutineContext()[Job]
                    activeGenerationJob.set(job)
                    val cancellationHandle = job?.invokeOnCompletion(
                        onCancelling = true,
                        invokeImmediately = false
                    ) { cause ->
                        if (cause is CancellationException) {
                            ignoreOrdinaryCleanupFailure { nativeCancelGeneration() }
                        }
                    }

                    val response = StringBuilder()
                    mutableState.value = mutableState.value.copy(
                        generating = true,
                        response = "",
                        error = null
                    )
                    try {
                        suspend fun collectResponse(request: String) {
                            currentCoroutineContext().ensureActive()
                            val promptResult = nativeProcessUserPrompt(request, maxPredictionTokens)
                            currentCoroutineContext().ensureActive()
                            if (promptResult != 0) {
                                throw IllegalStateException(
                                    "llama.cpp could not prepare this prompt within the model's context window."
                                )
                            }

                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val token = nativeGenerateNextToken() ?: break
                                if (token.isNotEmpty()) {
                                    if (response.length + token.length > maxResponseChars) {
                                        nativeCancelGeneration()
                                        throw IllegalStateException(
                                            "The GGUF response exceeded the display safety limit."
                                        )
                                    }
                                    response.append(token)
                                    mutableState.value = mutableState.value.copy(
                                        response = LocalAssistantResponseFormatter.visibleAnswer(response.toString())
                                    )
                                }
                            }
                            currentCoroutineContext().ensureActive()
                        }

                        collectResponse(prompt)
                        if (LocalAssistantResponseFormatter.needsSpacingRepair(response.toString())) {
                            // One bounded repair preserves the model's meaning while fixing
                            // joined words; it must not invent facts or alter the requested language.
                            response.setLength(0)
                            mutableState.value = mutableState.value.copy(response = "")
                            collectResponse(
                                "Rewrite your immediately previous answer in the language the user requested; " +
                                    "use clear English if no other language was requested. Put an ordinary space " +
                                    "between every word. Use complete, correctly ordered sentences, normal " +
                                    "punctuation and short paragraphs. Preserve the same facts and meaning. " +
                                    "Do not add details, do not join words together, and do not mention this instruction."
                            )
                        }
                        currentCoroutineContext().ensureActive()
                        mutableState.value = mutableState.value.copy(
                            response = LocalAssistantResponseFormatter.format(response.toString())
                        )

                        if (!modelFileMatchesIdentity(modelFile, expectedIdentity)) {
                            releaseNativeModel()
                            mutableState.value = mutableState.value.withModelFileInvalidated(
                                "The GGUF file changed during inference. The response was discarded; reload the model."
                            )
                        } else if (response.isBlank()) {
                            mutableState.value = mutableState.value.copy(
                                response = "",
                                error = "The GGUF model returned an empty response. Try a different chat-tuned model."
                            )
                        } else {
                            mutableState.value = mutableState.value.copy(
                                response = LocalAssistantResponseFormatter.format(response.toString()),
                                error = null
                            )
                        }
                    } catch (cancelled: CancellationException) {
                        ignoreOrdinaryCleanupFailure { nativeCancelGeneration() }
                        mutableState.value = mutableState.value.withIncompleteGenerationFailure(null)
                        throw cancelled
                    } catch (memoryError: OutOfMemoryError) {
                        ignoreOrdinaryCleanupFailure { nativeCancelGeneration() }
                        val failedName = modelFile.name
                        releaseNativeModel()
                        shutdownNativeBackend()
                        mutableState.value = mutableState.value.withNativeMemoryFailure(
                            "The device ran out of memory during GGUF inference. The model was unloaded; try a smaller quantised model."
                        ).copy(modelName = failedName)
                    } catch (error: Exception) {
                        mutableState.value = mutableState.value.withIncompleteGenerationFailure(
                            error.message ?: "GGUF generation failed."
                        )
                    } finally {
                        cancellationHandle?.dispose()
                        activeGenerationJob.compareAndSet(job, null)
                        mutableState.value = mutableState.value.copy(generating = false)
                    }
                }
            }
        } finally {
            generationGuard.finish()
        }
    }

    override suspend fun unload() {
        cancelGeneration()
        withContext(dispatcher) {
            mutex.withLock {
                check(!closed.get()) { "The GGUF runtime is closed." }
                releaseNativeModel()
                shutdownNativeBackend()
                mutableState.value = LocalModelState()
            }
        }
    }

    override suspend fun resetConversation() = withContext(dispatcher) {
        mutex.withLock {
            check(!closed.get()) { "The GGUF runtime is closed." }
            check(nativeModelLoaded) { "Load a GGUF model before resetting its conversation." }
            val resetResult = nativeProcessSystemPrompt(LocalAssistantInstruction.SYSTEM)
            if (resetResult != 0) {
                mutableState.value = mutableState.value.withConversationResetFailure(
                    "The GGUF conversation could not be reset within the model context.",
                    previousConversationAvailable = nativeModelLoaded
                )
                throw IllegalStateException("The GGUF conversation could not be reset.")
            }
            mutableState.value = mutableState.value.copy(ready = true, generating = false, response = "", error = null)
        }
    }

    private fun shutdownNativeBackend() {
        if (!initialized) return
        ignoreOrdinaryCleanupFailure { nativeShutdown() }
        initialized = false
    }

    private fun releaseNativeModel() {
        if (nativeModelLoaded) {
            ignoreOrdinaryCleanupFailure { nativeCancelGeneration() }
            ignoreOrdinaryCleanupFailure { nativeUnloadModel() }
        }
        nativeModelLoaded = false
        loadedFile = null
        loadedIdentity = null
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        activeGenerationJob.getAndSet(null)?.cancel(CancellationException("The GGUF runtime is closing."))
        if (initialized) ignoreOrdinaryCleanupFailure { nativeCancelGeneration() }
        scope.launch {
            try {
                mutex.withLock {
                    releaseNativeModel()
                    shutdownNativeBackend()
                }
            } finally {
                mutableState.value = LocalModelState()
                scope.cancel()
                dispatcher.close()
            }
        }
    }
}
