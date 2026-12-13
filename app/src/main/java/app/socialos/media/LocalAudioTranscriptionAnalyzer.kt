package app.socialos.media

import java.io.File

/** Audio analysis gate. Never claims transcription when no compatible local model is ready. */
object LocalAudioTranscriptionAnalyzer {
    private const val MAX_TRANSCRIPT_CHARS = 6_000
    private const val ANALYZER_ID = "phoenix-local-audio-asr-v1"

    fun supportsAudio(mimeType: String, fileName: String?): Boolean {
        val mime = mimeType.substringBefore(';').trim().lowercase()
        val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return ext in setOf("wav", "m4a", "mp3", "opus", "ogg", "aac", "3gp") ||
            mime.startsWith("audio/") ||
            mime == "video/3gpp"
    }

    suspend fun analyse(file: File, mimeType: String, fileName: String?, language: String? = null): LocalMediaAnalysis {
        require(file.isFile && file.length() in 1L..TemporaryMediaProcessor.DEFAULT_MAX_BYTES) {
            "Audio file is missing or exceeds the local analysis size limit."
        }
        val provider = OfflineSpeechRecognizerRegistry.current()
            ?: return LocalMediaAnalysis(
                category = "audio_metadata",
                description = "Audio is linked to its original message. No compatible offline speech model is installed, so no transcript was generated.",
                analyzerId = "metadata-only"
            )
        val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        require(ext == "wav" || mimeType.substringBefore(';').trim().equals("audio/wav", true) ||
            mimeType.substringBefore(';').trim().equals("audio/x-wav", true)) {
            "This installed recognizer adapter currently accepts PCM WAV input only."
        }
        val audio = LocalPcmWavReader.read(file)
        val transcript = provider.transcribe(audio.samples, audio.sampleRate, language)
            .filterNot { it.isISOControl() || it == '\u0000' }
            .take(MAX_TRANSCRIPT_CHARS)
            .trim()
        return LocalMediaAnalysis(
            category = "audio_transcript",
            description = if (transcript.isBlank()) "No speech was recognised." else "Speech transcribed locally (NaNs).",
            analyzerId = "$ANALYZER_ID:${provider.engineId}:${provider.modelId}",
            transcript = transcript.ifBlank { null }
        )
    }
}
