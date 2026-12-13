package app.socialos.media

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Owns the explicit user-installed speech model and opt-in transcription state. */
object LocalSpeechModelManager {
    private const val PREFERENCES = "phoenix_local_speech"
    private const val KEY_ENABLED = "transcription_enabled"
    private const val KEY_LANGUAGE = "transcription_language"

    fun selectedLanguage(context: Context): String =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, "auto")
            ?.takeIf { it in setOf("auto", "en", "hi") }
            ?: "auto"

    fun setLanguage(context: Context, language: String) {
        require(language in setOf("auto", "en", "hi"))
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit().putString(KEY_LANGUAGE, language).apply()
    }

    fun modelRoot(context: Context): File = File(context.filesDir, "offline-models")

    fun isTranscriptionEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun isModelInstalled(context: Context): Boolean {
        val root = modelRoot(context)
        val model = WhisperTinyModelPack.metadata(File(root, WhisperTinyModelPack.MODEL_ID))
        return model?.validateForLocalUse(root) == true
    }

    suspend fun importModel(context: Context, uri: Uri): File = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri)
            ?: error("PhoenixOS could not open the selected model archive.")
        input.use { WhisperTinyModelPack.install(it, modelRoot(context)) }
    }

    suspend fun setTranscriptionEnabled(context: Context, enabled: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            if (enabled) {
                val root = modelRoot(context)
                val directory = File(root, WhisperTinyModelPack.MODEL_ID)
                val model = WhisperTinyModelPack.metadata(directory)
                require(model != null && model.validateForLocalUse(root)) {
                    "Import a valid multilingual Whisper Tiny model into PhoenixOS before enabling transcription."
                }
                val activityManager = context.getSystemService(ActivityManager::class.java)
                val memoryInfo = ActivityManager.MemoryInfo()
                activityManager.getMemoryInfo(memoryInfo)
                require(!memoryInfo.lowMemory && memoryInfo.availMem >= 650L * 1024L * 1024L) {
                    "There is not enough free memory to safely load Whisper Tiny right now. Close other apps and try again."
                }
                val recognizer = SherpaOnnxWhisperTinyRecognizer(directory)
                val previous = OfflineSpeechRecognizerRegistry.current()
                if (previous is AutoCloseable) runCatching { previous.close() }
                OfflineSpeechRecognizerRegistry.register(recognizer)
                preferences.edit().putBoolean(KEY_ENABLED, true).apply()
                true
            } else {
                val previous = OfflineSpeechRecognizerRegistry.current()
                if (previous is AutoCloseable) runCatching { previous.close() }
                OfflineSpeechRecognizerRegistry.clear()
                preferences.edit().putBoolean(KEY_ENABLED, false).apply()
                false
            }
        }

    suspend fun restoreIfEnabled(context: Context): Boolean {
        if (!isTranscriptionEnabled(context)) {
            OfflineSpeechRecognizerRegistry.clear()
            return false
        }
        val restored = runCatching { setTranscriptionEnabled(context, true) }.getOrDefault(false)
        if (!restored) {
            context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, false).apply()
        }
        return restored
    }

    suspend fun removeModel(context: Context) = withContext(Dispatchers.IO) {
        val previous = OfflineSpeechRecognizerRegistry.current()
        if (previous is AutoCloseable) runCatching { previous.close() }
        OfflineSpeechRecognizerRegistry.clear()
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, false).apply()
        val model = File(modelRoot(context), WhisperTinyModelPack.MODEL_ID)
        require(!model.exists() || model.deleteRecursively()) {
            "PhoenixOS could not remove the local speech model."
        }
    }
}
