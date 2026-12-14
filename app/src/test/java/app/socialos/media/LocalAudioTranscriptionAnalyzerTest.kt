package app.socialos.media

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LocalAudioTranscriptionAnalyzerTest {
    @After
    fun clearRecognizer() {
        OfflineSpeechRecognizerRegistry.clear()
    }

    @Test
    fun supportedAudioExtensionsAreRecognised() {
        listOf("wav", "m4a", "mp3", "opus", "ogg", "aac", "3gp").forEach { extension ->
            assertTrue(
                extension,
                LocalAudioTranscriptionAnalyzer.supportsAudio("application/octet-stream", "voice.$extension")
            )
        }
    }

    @Test
    fun audioMimeTypesAreRecognisedWithoutAnExtension() {
        assertTrue(LocalAudioTranscriptionAnalyzer.supportsAudio("audio/ogg; codecs=opus", null))
        assertTrue(LocalAudioTranscriptionAnalyzer.supportsAudio("video/3gpp", null))
        assertFalse(LocalAudioTranscriptionAnalyzer.supportsAudio("image/jpeg", null))
    }

    @Test
    fun missingRecognizerReturnsHonestMetadataOnlyResult() = runBlocking {
        val directory = Files.createTempDirectory("phoenix-audio-metadata").toFile()
        val file = File(directory, "voice.ogg")
        try {
            file.writeBytes(byteArrayOf(1, 2, 3))
            val result = LocalAudioTranscriptionAnalyzer.analyse(
                file = file,
                mimeType = "audio/ogg",
                fileName = "voice.ogg"
            )
            assertEquals("audio_metadata", result.category)
            assertEquals("metadata-only", result.analyzerId)
            assertTrue(result.transcript == null)
            assertTrue(result.description.contains("No compatible offline speech model"))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun installedRecognizerProducesTranscriptFromLocalWav() = runBlocking {
        val directory = Files.createTempDirectory("phoenix-audio-transcript").toFile()
        val file = File(directory, "voice.wav")
        val recognizer = FakeRecognizer()
        try {
            file.writeBytes(oneSecondSilentWav())
            OfflineSpeechRecognizerRegistry.register(recognizer)
            val result = LocalAudioTranscriptionAnalyzer.analyse(
                file = file,
                mimeType = "audio/wav",
                fileName = "voice.wav",
                language = "hi"
            )
            assertEquals("audio_transcript", result.category)
            assertEquals("A local test transcript.", result.transcript)
            assertTrue(result.analyzerId.contains("fake-engine"))
            assertEquals("hi", recognizer.receivedLanguage)
        } finally {
            directory.deleteRecursively()
        }
    }

    private class FakeRecognizer : OfflineSpeechRecognizer {
        override val engineId = "fake-engine"
        override val modelId = "fake-model"
        override val supportedLanguages = setOf("en", "hi")
        var receivedLanguage: String? = null

        override suspend fun transcribe(samples: FloatArray, sampleRate: Int, language: String?): String {
            assertEquals(16_000, sampleRate)
            assertEquals(16_000, samples.size)
            receivedLanguage = language
            return "A local test transcript."
        }
    }

    private fun oneSecondSilentWav(): ByteArray {
        val pcm = ByteArray(16_000 * 2)
        val output = java.io.ByteArrayOutputStream()
        fun writeAscii(value: String) = output.write(value.toByteArray(Charsets.US_ASCII))
        fun write16(value: Int) {
            output.write(value and 0xff)
            output.write((value shr 8) and 0xff)
        }
        fun write32(value: Int) {
            repeat(4) { shift -> output.write((value shr (8 * shift)) and 0xff) }
        }
        writeAscii("RIFF")
        write32(36 + pcm.size)
        writeAscii("WAVE")
        writeAscii("fmt ")
        write32(16)
        write16(1)
        write16(1)
        write32(16_000)
        write32(32_000)
        write16(2)
        write16(16)
        writeAscii("data")
        write32(pcm.size)
        output.write(pcm)
        return output.toByteArray()
    }

    @Test
    fun modelPackMustBeInsideDedicatedRootAndOffline() {
        val directory = Files.createTempDirectory("phoenix-model-validation").toFile()
        val root = File(directory, "models").apply { mkdirs() }
        val valid = File(root, "whisper-tiny").apply { mkdirs() }
        File(valid, "encoder.onnx").writeBytes(byteArrayOf(1))
        val outside = File(directory, "models-escape").apply { mkdirs() }
        try {
            val validPack = model(valid)
            assertTrue(validPack.validateForLocalUse(root))
            assertFalse(model(outside).validateForLocalUse(root))
            assertFalse(model(valid, requiresNetwork = true).validateForLocalUse(root))
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun model(directory: File, requiresNetwork: Boolean = false) = OfflineSpeechModel(
        modelId = "whisper-tiny-multilingual",
        displayName = "Whisper Tiny",
        engineId = "sherpa-onnx",
        modelDirectory = directory,
        languages = setOf("en", "hi"),
        estimatedBytes = null,
        quantization = "int8",
        requiresNetwork = requiresNetwork
    )
}
