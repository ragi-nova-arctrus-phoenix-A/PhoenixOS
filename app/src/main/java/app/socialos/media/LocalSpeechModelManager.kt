package app.socialos.media

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Owns the explicit user-installed speech model and opt-in transcription state. */
object LocalSpeechModelManager {
    private const val PREFERENCES = "phoenix_local_speech"
    private const val KEY_ENABLED = "transcription_enabled"

    fun modelRoot(context: Context): File = File(context.filesDir, "offline-models")

    fun isTranscriptionEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun isModelInstalled(context: Context): Boolean =
        WhisperTinyModelPack.validate(File(modelRoot(context), WhisperTinyModelPack.MODEL_ID))

    suspend fun importModel(context: Context, uri: Uri): File = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri)
            ?: error("PhoenixOS could not open the selected model archive.")
        input.use { WhisperTinyModelPack.install(it, modelRoot(context)) }
    }

    suspend fun setTranscriptionEnabled(context: Context, enabled: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            if (enabled) {
                val directory = File(modelRoot(context), WhisperTinyModelPack.MODEL_ID)
                require(WhisperTinyModelPack.validate(directory)) {
                    "Import the multilingual Whisper Tiny model before enabling transcription."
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
        return runCatching { setTranscriptionEnabled(context, true) }.getOrDefault(false)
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
