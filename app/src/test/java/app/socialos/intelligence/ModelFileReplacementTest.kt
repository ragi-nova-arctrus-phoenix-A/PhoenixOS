package app.socialos.intelligence

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelFileReplacementTest {
    @Test
    fun replacesExistingModelAndRemovesBackup() {
        withTemporaryDirectory { directory ->
            val target = File(directory, "model.litertlm").apply { writeText("old model") }
            val staged = File(directory, "model.importing").apply { writeText("new model") }

            ModelFileReplacement.replace(staged, target)

            assertEquals("new model", target.readText())
            assertFalse(staged.exists())
            assertFalse(File(directory, "model.litertlm.previous").exists())
        }
    }

    @Test
    fun restoresExistingModelWhenStagedFileCannotBeInstalled() {
        withTemporaryDirectory { directory ->
            val target = File(directory, "model.litertlm").apply { writeText("known good model") }
            val missingStage = File(directory, "missing.importing")

            try {
                ModelFileReplacement.replace(missingStage, target)
                throw AssertionError("Expected replacement to fail")
            } catch (_: Exception) {
                // Expected: the previous model must remain available.
            }

            assertEquals("known good model", target.readText())
            assertFalse(File(directory, "model.litertlm.previous").exists())
        }
    }

    @Test
    fun installsFirstModelWhenNoPreviousModelExists() {
        withTemporaryDirectory { directory ->
            val target = File(directory, "model.litertlm")
            val staged = File(directory, "model.importing").apply { writeText("first model") }

            ModelFileReplacement.replace(staged, target)

            assertTrue(target.isFile)
            assertEquals("first model", target.readText())
        }
    }


    @Test
    fun recoversPreviousModelAfterInterruptedReplacement() {
        withTemporaryDirectory { directory ->
            val target = File(directory, "model.litertlm")
            val backup = File(directory, "model.litertlm.previous").apply { writeText("known good model") }

            ModelFileReplacement.recover(target)

            assertEquals("known good model", target.readText())
            assertFalse(backup.exists())
        }
    }

    @Test
    fun removesStaleBackupWhenNewModelIsAlreadyInstalled() {
        withTemporaryDirectory { directory ->
            val target = File(directory, "model.litertlm").apply { writeText("new model") }
            val backup = File(directory, "model.litertlm.previous").apply { writeText("old model") }

            ModelFileReplacement.recover(target)

            assertEquals("new model", target.readText())
            assertFalse(backup.exists())
        }
    }

    private fun withTemporaryDirectory(block: (File) -> Unit) {
        val directory = Files.createTempDirectory("phoenix-model-test").toFile()
        try {
            block(directory)
        } finally {
            directory.deleteRecursively()
        }
    }
}
