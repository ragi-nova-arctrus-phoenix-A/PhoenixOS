package app.socialos.media

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * CPU-only adapter for the official sherpa-onnx Kotlin API and a user-installed
 * multilingual Whisper Tiny int8 pack. It never downloads or retains audio.
 */
class SherpaOnnxWhisperTinyRecognizer(
    private val modelDirectory: File,
    private val threads: Int = 2
) : OfflineSpeechRecognizer, AutoCloseable {
    override val engineId: String = "sherpa-onnx"
    override val modelId: String = "whisper-tiny-multilingual-int8"
    override val supportedLanguages: Set<String> = setOf("auto", "en", "hi")

    private val inferenceLock = Any()
    @Volatile private var closed = false
    private val recognizer: OfflineRecognizer

    init {
        require(threads in 1..4) { "Speech inference thread count must be between 1 and 4." }
        val model = WhisperTinyModelPack.metadata(modelDirectory)
        val root = modelDirectory.parentFile
            ?: error("The local speech-model directory has no parent.")
        require(model != null && model.validateForLocalUse(root)) {
            "The multilingual Whisper Tiny int8 model pack is incomplete or outside the private model directory."
        }
        recognizer = OfflineRecognizer(config = createConfig(language = ""))
    }

    override suspend fun transcribe(
        samples: FloatArray,
        sampleRate: Int,
        language: String?
    ): String = withContext(Dispatchers.IO) {
        require(sampleRate == LocalPcmWavReader.TARGET_SAMPLE_RATE) {
            "Speech recognition expects mono 16 kHz audio."
        }
        require(samples.isNotEmpty() && samples.size <=
            LocalPcmWavReader.TARGET_SAMPLE_RATE * LocalPcmWavReader.MAX_DURATION_SECONDS) {
            "Audio sample count is outside the local transcription limit."
        }
        require(samples.all { it.isFinite() && it in -1.0f..1.0f }) {
            "Audio contains invalid or out-of-range samples."
        }
        val languageCode = language?.trim()?.lowercase().orEmpty()
        require(languageCode.isEmpty() || languageCode in supportedLanguages) {
            "The selected language is not enabled for this model."
        }

        synchronized(inferenceLock) {
            check(!closed) { "The local speech recognizer has been closed." }
            val stream = recognizer.createStream()
            try {
                if (languageCode.isNotEmpty() && languageCode != "auto") {
                    stream.setOption("language", languageCode)
                }
                stream.acceptWaveform(samples, sampleRate)
                recognizer.decode(stream)
                recognizer.getResult(stream).text
            } finally {
                stream.release()
            }
        }
    }

    override fun close() {
        synchronized(inferenceLock) {
            if (!closed) {
                recognizer.release()
                closed = true
            }
        }
    }

    private fun createConfig(language: String) = OfflineRecognizerConfig(
        featConfig = FeatureConfig(sampleRate = 16_000, featureDim = 80, dither = 0.0f),
        modelConfig = OfflineModelConfig(
            whisper = OfflineWhisperModelConfig(
                encoder = File(modelDirectory, WhisperTinyModelPack.ENCODER_FILE).absolutePath,
                decoder = File(modelDirectory, WhisperTinyModelPack.DECODER_FILE).absolutePath,
                language = language,
                task = "transcribe",
                enableTokenTimestamps = false,
                enableSegmentTimestamps = false
            ),
            tokens = File(modelDirectory, WhisperTinyModelPack.TOKENS_FILE).absolutePath,
            numThreads = threads,
            debug = false,
            provider = "cpu",
            modelType = "whisper"
        ),
        decodingMethod = "greedy_search"
    )
}
