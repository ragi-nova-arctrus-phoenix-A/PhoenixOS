package app.socialos.intelligence

import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalModelProviderRegistryTest {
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
    fun recognisesGgufButDoesNotClaimItCanLoadIt() {
        val model = File.createTempFile("phoenix-model-", ".gguf")
        try {
            val info = LocalModelProviderRegistry.inspect(model)
            assertEquals(LocalModelFormat.GGUF, info.format)
            assertFalse(info.compatible)
            assertTrue(info.explanation.contains("no GGUF runtime adapter"))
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
    fun recognizesUppercaseModelExtensionUnderTurkishLocale() {
        val previousLocale = Locale.getDefault()
        val model = File.createTempFile("phoenix-model-", ".LITERTLM")
        try {
            model.writeBytes(ByteArray(1024 * 1024))
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))

            val info = LocalModelProviderRegistry.inspect(model)

            assertEquals(LocalModelFormat.LITERT_LM, info.format)
            assertTrue(info.compatible)
        } finally {
            Locale.setDefault(previousLocale)
            model.delete()
        }
    }

}
