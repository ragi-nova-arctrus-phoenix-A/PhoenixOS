package app.socialos.intelligence

import app.socialos.data.SocialMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalMemoryEngineTest {
    private fun message(id: Long, body: String, outgoing: Boolean = false) = SocialMessage(
        id = id,
        platform = "test",
        sender = if (outgoing) "self" else "peer",
        body = body,
        receivedAt = id * 1_000L,
        conversationKey = "conversation-$id",
        isOutgoing = outgoing
    )

    @Test fun buildsEvidenceLinkedMemoryOnlyFromTheLinkedPersonMessages() {
        val result = LocalMemoryEngine.analysePerson(
            "contact-a",
            listOf(
                message(1, "I love planning trips"),
                message(2, "The train tickets are booked"),
                message(3, "That holiday was wonderful"),
                message(4, "You should travel more", outgoing = true)
            ),
            10_000L
        )

        assertEquals(1, result.size)
        assertEquals("observed", result.single().insight.origin)
        assertEquals(listOf(1L, 2L, 3L), result.single().evidence.map { it.messageId })
    }

    @Test fun ignoresUnpersistedRowsBecauseTheyCannotProvideDurableEvidence() {
        val result = LocalMemoryEngine.analysePerson(
            "contact-a",
            listOf(
                message(0, "I like trips"),
                message(0, "I like trains"),
                message(0, "I like holidays")
            ),
            10_000L
        )
        assertTrue(result.isEmpty())
    }

    @Test fun promptMemoryNamesItsPersonAndDistinguishesObservationFromConfirmation() {
        val draft = LocalMemoryEngine.analysePerson(
            "contact-a",
            listOf(message(1, "I love movies"), message(2, "That film was great"), message(3, "Let's watch a series")),
            10_000L
        ).single()

        val observed = LocalMemoryEngine.promptLine("Aarav", draft.insight)
        assertTrue(observed.startsWith("Aarav — Observed repeatedly"))
        assertTrue(observed.contains("entertainment"))

        val confirmed = LocalMemoryEngine.promptLine("Aarav", draft.insight.copy(
            origin = "user_confirmed",
            statement = "Aarav is my cousin."
        ))
        assertEquals("Aarav — User-confirmed: Aarav is my cousin.", confirmed)
    }

    @Test fun doesNotEmitPromptLinesForBlankNamesOrStatements() {
        val draft = LocalMemoryEngine.analysePerson(
            "contact-a",
            listOf(message(1, "I love movies"), message(2, "That film was great"), message(3, "Let's watch a series")),
            10_000L
        ).single()
        assertEquals("", LocalMemoryEngine.promptLine(" ", draft.insight))
        assertEquals("", LocalMemoryEngine.promptLine("Aarav", draft.insight.copy(statement = " ")))
    }
}
