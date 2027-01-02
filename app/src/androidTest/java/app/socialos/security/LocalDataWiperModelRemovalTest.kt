package app.socialos.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.socialos.intelligence.LocalModelStore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class LocalDataWiperModelRemovalTest {
    @Test
    fun fullWipeModelCleanupRemovesBothLiteRtAndGgufSlots() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val directory = context.getExternalFilesDir("models") ?: File(context.filesDir, "models")
        assertTrue(directory.exists() || directory.mkdirs())
        val files = listOf(
            File(directory, "phoenix-local-model.litertlm"),
            File(directory, "phoenix-local-model.litertlm.importing"),
            File(directory, "phoenix-local-model.litertlm.previous"),
            File(directory, "phoenix-local-model.gguf"),
            File(directory, "phoenix-local-model.gguf.importing"),
            File(directory, "phoenix-local-model.gguf.previous")
        )
        try {
            files.forEach { it.writeBytes(ByteArray(1024)) }
            assertTrue(LocalModelStore.removeAllImportedModels(context))
            files.forEach { file -> assertFalse("Expected ${file.name} to be removed", file.exists()) }
        } finally {
            files.forEach { it.delete() }
        }
    }
}
