package app.socialos.intelligence

import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalModelProviderRegistryTest {
    @Test
    fun registersBothLocalInferenceProviders() {
        assertEquals(
            setOf("google-litert-lm", "llama-cpp-gguf"),
            LocalModelProviderRegistry.availableProviders().map { it.id }.toSet()
        )
    }

    @Test
    fun recognisesSupportedLiteRtLmFiles() {
        val model = File.createTempFile("phoenix-model-", ".litertlm")
        try {
            model.writeBytes(ByteArray(1024 * 1024))
            val info = LocalModelProviderRegistry.inspect(model)
            assertEquals(LocalModelFormat.LITERT_LM, info.format)
            assertTrue(info.compatible)
            assertTrue(info.explanation.contains("accepted"))
            assertEquals("google-litert-lm", LocalModelProviderRegistry.providerFor(model)?.id)
        } finally {
            model.delete()
        }
    }

    @Test
    fun recognisesAndRoutesValidGgufFiles() {
        val model = File.createTempFile("phoenix-model-", ".gguf")
        try {
            writeValidGguf(model)
            val info = LocalModelProviderRegistry.inspect(model)
            assertEquals(LocalModelFormat.GGUF, info.format)
            assertTrue(info.compatible)
            assertTrue(info.explanation.contains("llama.cpp"))
            assertEquals("llama-cpp-gguf", LocalModelProviderRegistry.providerFor(model)?.id)
        } finally {
            model.delete()
        }
    }

    @Test
    fun rejectsMalformedGgufHeadersBeforeRuntimeLoading() {
        val model = File.createTempFile("phoenix-model-", ".gguf")
        try {
            model.writeBytes(ByteArray(1024 * 1024))
            val info = LocalModelProviderRegistry.inspect(model)
            assertFalse(info.compatible)
            assertTrue(info.explanation.contains("header"))
            assertEquals(null, LocalModelProviderRegistry.providerFor(model))
        } finally {
            model.delete()
        }
    }

    @Test
    fun recognisesSafetensorsButRequiresConversion() {
        val model = File.createTempFile("phoenix-model-", ".safetensors")
        try {
            val info = LocalModelProviderRegistry.inspect(model)
            assertEquals(LocalModelFormat.SAFETENSORS, info.format)
            assertFalse(info.compatible)
            assertTrue(info.explanation.contains("converted"))
        } finally {
            model.delete()
        }
    }

    @Test
    fun rejectsUnknownAndTooSmallModelFiles() {
        val unknown = File.createTempFile("phoenix-model-", ".bin")
        val tooSmall = File.createTempFile("phoenix-model-", ".litertlm")
        try {
            assertEquals(LocalModelFormat.UNKNOWN, LocalModelProviderRegistry.inspect(unknown).format)
            assertFalse(LocalModelProviderRegistry.inspect(unknown).compatible)
            assertFalse(LocalModelProviderRegistry.inspect(tooSmall).compatible)
        } finally {
            unknown.delete()
            tooSmall.delete()
        }
    }

    @Test
    fun recognisesUppercaseModelExtensionsUnderTurkishLocale() {
        val previousLocale = Locale.getDefault()
        val lite = File.createTempFile("phoenix-model-", ".LITERTLM")
        val gguf = File.createTempFile("phoenix-model-", ".GGUF")
        try {
            lite.writeBytes(ByteArray(1024 * 1024))
            writeValidGguf(gguf)
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals(LocalModelFormat.LITERT_LM, LocalModelProviderRegistry.inspect(lite).format)
            assertTrue(LocalModelProviderRegistry.inspect(lite).compatible)
            assertEquals(LocalModelFormat.GGUF, LocalModelProviderRegistry.inspect(gguf).format)
            assertTrue(LocalModelProviderRegistry.inspect(gguf).compatible)
        } finally {
            Locale.setDefault(previousLocale)
            lite.delete()
            gguf.delete()
        }
    }

    private fun writeValidGguf(file: File) {
        val header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
            .put(byteArrayOf(0x47, 0x47, 0x55, 0x46))
            .putInt(3)
            .putLong(1L)
            .putLong(1L)
            .array()
        FileOutputStream(file).use { output ->
            output.write(header)
            output.write(ByteArray(1024 * 1024 - header.size))
        }
    }
}
