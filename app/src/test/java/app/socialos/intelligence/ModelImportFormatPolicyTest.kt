package app.socialos.intelligence

import java.io.IOException
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelImportFormatPolicyTest {
    @Test fun acceptsLiteRtLmBundlesCaseInsensitively() {
        assertTrue(ModelImportFormatPolicy.resolve("Phoenix-Qwen.litertlm") == LocalModelFormat.LITERT_LM)
        assertTrue(ModelImportFormatPolicy.resolve("PHOENIX.LITERTLM") == LocalModelFormat.LITERT_LM)
    }

    @Test fun acceptsGgufModelsForTheLlamaCppProvider() {
        assertTrue(ModelImportFormatPolicy.resolve("qwen2.5-0.5b-instruct-q4_k_m.gguf") == LocalModelFormat.GGUF)
        assertTrue(ModelImportFormatPolicy.resolve("PHOENIX.GGUF") == LocalModelFormat.GGUF)
    }

    @Test fun explainsThatSafetensorsMustBeConverted() {
        val message = failureMessage("model.safetensors")
        assertTrue(message.contains("Safetensors"))
        assertTrue(message.contains(".litertlm"))
        assertTrue(message.contains(".gguf"))
    }

    @Test fun rejectsUnknownAndMissingExtensionsClearly() {
        assertTrue(failureMessage("model.bin").contains("Unsupported model format"))
        assertTrue(failureMessage(null).contains("Unsupported model format"))
    }

    private fun failureMessage(fileName: String?): String {
        try {
            ModelImportFormatPolicy.validateDisplayName(fileName)
            throw AssertionError("Expected unsupported model format to be rejected")
        } catch (error: IOException) {
            return error.message.orEmpty()
        }
    }
}
