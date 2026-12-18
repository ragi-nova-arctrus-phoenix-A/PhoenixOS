package app.socialos.intelligence

import java.io.IOException
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ModelImportFormatPolicyTest {
    @Test fun acceptsLiteRtLmBundlesCaseInsensitively() {
        ModelImportFormatPolicy.validateDisplayName("Phoenix-Qwen.litertlm")
        ModelImportFormatPolicy.validateDisplayName("PHOENIX.LITERTLM")
    }

    @Test fun explainsThatGgufIsNotSupportedByTheCurrentRuntime() {
        val message = failureMessage("qwen2.5-0.5b-instruct-q4_k_m.gguf")
        assertTrue(message.contains("GGUF"))
        assertTrue(message.contains("LiteRT-LM"))
        assertTrue(message.contains(".litertlm"))
        assertTrue(message.contains("not been copied"))
    }

    @Test fun explainsThatSafetensorsIsNotSupported() {
        val message = failureMessage("model.safetensors")
        assertTrue(message.contains("Safetensors"))
        assertTrue(message.contains(".litertlm"))
    }

    @Test fun rejectsUnknownAndMissingExtensionsClearly() {
        assertTrue(failureMessage("model.bin").contains("Unsupported model format"))
        assertTrue(failureMessage(null).contains("Unsupported model format"))
    }

    private fun failureMessage(fileName: String?): String {
        try {
            ModelImportFormatPolicy.validateDisplayName(fileName)
            fail("Expected unsupported model format to be rejected")
        } catch (error: IOException) {
            return error.message.orEmpty()
        }
    }
}
