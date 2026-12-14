package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
