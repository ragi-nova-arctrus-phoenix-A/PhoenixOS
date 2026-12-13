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
