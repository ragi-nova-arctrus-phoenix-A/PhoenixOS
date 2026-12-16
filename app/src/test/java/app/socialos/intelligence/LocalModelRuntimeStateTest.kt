package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalModelRuntimeStateTest {
    @Test fun failedGenerationClearsPartialResponseAndStopsGenerating() {
        val state = LocalModelState(
            generating = true,
            ready = true,
            response = "NATURAL: partial output",
            modelName = "local-model"
        )

        val failed = state.withIncompleteGenerationFailure("Local generation failed.")

        assertEquals("", failed.response)
        assertEquals(false, failed.generating)
        assertEquals("Local generation failed.", failed.error)
        assertEquals("local-model", failed.modelName)
    }

    @Test fun cancelledGenerationClearsPartialResponseWithoutShowingAnError() {
        val state = LocalModelState(
            generating = true,
            ready = true,
            response = "FRIENDLY: incomplete output"
        )

        val cancelled = state.withIncompleteGenerationFailure(null)

        assertEquals("", cancelled.response)
        assertEquals(false, cancelled.generating)
        assertNull(cancelled.error)
    }

    @Test fun inferencePreflightBlockClearsDraftButKeepsLoadedModelReady() {
        val state = LocalModelState(
            ready = true,
            generating = true,
            response = "NATURAL: stale partial output",
            modelName = "local-model"
        )

        val blocked = state.withInferenceBlocked("Inference paused.")

        assertEquals(true, blocked.ready)
        assertEquals(false, blocked.generating)
        assertEquals("", blocked.response)
        assertEquals("Inference paused.", blocked.error)
        assertEquals("local-model", blocked.modelName)
    }

    @Test fun cancelledConversationResetCanKeepThePreviousConversationReady() {
        val state = LocalModelState(
            ready = true,
            generating = false,
            response = "An older draft"
        )

        val afterResetFailure = state.withConversationResetFailure(
            "Reset was cancelled.",
            previousConversationAvailable = true
        )

        assertEquals(true, afterResetFailure.ready)
        assertEquals(false, afterResetFailure.generating)
        assertEquals("", afterResetFailure.response)
        assertEquals("Reset was cancelled.", afterResetFailure.error)
    }

    @Test fun conversationResetFailureMarksRuntimeNotReadyWhenNoPreviousConversationExists() {
        val state = LocalModelState(ready = false, response = "stale")
        val afterResetFailure = state.withConversationResetFailure(
            "Reset failed.",
            previousConversationAvailable = false
        )

        assertEquals(false, afterResetFailure.ready)
        assertEquals("", afterResetFailure.response)
    }

    @Test fun modelLoadOutOfMemoryClearsLoadingAndReportsTheModelName() {
        val state = LocalModelState(
            loading = true,
            ready = false,
            response = "stale",
            modelName = "old-model"
        )

        val failed = state.withModelLoadMemoryFailure(
            "Not enough memory.",
            "new-model"
        )

        assertEquals(false, failed.loading)
        assertEquals(false, failed.ready)
        assertEquals("", failed.response)
        assertEquals("Not enough memory.", failed.error)
        assertEquals("new-model", failed.modelName)
    }

    @Test fun changedModelFileInvalidatesRuntimeAndClearsPartialDraft() {
        val state = LocalModelState(
            loading = true,
            ready = true,
            generating = true,
            response = "NATURAL: stale output",
            modelName = "local-model"
        )

        val invalidated = state.withModelFileInvalidated("Model file changed.")

        assertEquals(false, invalidated.loading)
        assertEquals(false, invalidated.ready)
        assertEquals(false, invalidated.generating)
        assertEquals("", invalidated.response)
        assertEquals("Model file changed.", invalidated.error)
        assertEquals("local-model", invalidated.modelName)
    }

    @Test fun nativeMemoryFailureInvalidatesRuntimeAndClearsPartialDraft() {
        val state = LocalModelState(
            ready = true,
            generating = true,
            response = "THOUGHTFUL: incomplete output",
            modelName = "local-model"
        )

        val failed = state.withNativeMemoryFailure("Out of memory.")

        assertEquals(false, failed.ready)
        assertEquals(false, failed.generating)
        assertEquals("", failed.response)
        assertEquals("Out of memory.", failed.error)
    }
    @Test fun nativeCleanupAttemptsBothHandlesAfterAnOrdinaryCloseFailure() {
        var engineCloseAttempted = false

        closeNativeResources(
            closeConversation = { throw IllegalStateException("conversation close failed") },
            closeEngine = { engineCloseAttempted = true }
        )

        assertTrue(engineCloseAttempted)
    }

    @Test fun nativeCleanupRethrowsFatalMemoryErrorOnlyAfterAttemptingBothHandles() {
        val fatal = OutOfMemoryError("native close exhausted memory")
        var engineCloseAttempted = false

        try {
            closeNativeResources(
                closeConversation = { throw fatal },
                closeEngine = { engineCloseAttempted = true }
            )
            throw AssertionError("Expected the fatal memory error to propagate")
        } catch (actual: OutOfMemoryError) {
            assertSame(fatal, actual)
        }

        assertTrue(engineCloseAttempted)
    }

    @Test fun ordinaryCleanupHelperDoesNotSwallowFatalMemoryErrors() {
        val fatal = OutOfMemoryError("cleanup exhausted memory")

        try {
            ignoreOrdinaryCleanupFailure { throw fatal }
            throw AssertionError("Expected the fatal memory error to propagate")
        } catch (actual: OutOfMemoryError) {
            assertSame(fatal, actual)
        }
    }

}
