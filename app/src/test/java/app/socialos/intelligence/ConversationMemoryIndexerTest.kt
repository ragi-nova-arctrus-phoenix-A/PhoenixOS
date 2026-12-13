package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationMemoryIndexerTest {
    @Test fun extractsUsefulTermsFromEnglishAndHinglishText() {
        val terms = ConversationMemoryIndexer.extractTerms(
            "Kal college project ke liye database design discuss karte hain"
        )
        assertTrue(terms.contains("college"))
        assertTrue(terms.contains("project"))
        assertTrue(terms.contains("database"))
        assertFalse(terms.contains("liye"))
        assertFalse(terms.contains("karte"))
    }

    @Test fun termExtractionIsDeterministicAndBounded() {
        val body = "travel travel plans weekend beach hotel booking train tickets"
        val first = ConversationMemoryIndexer.extractTerms(body)
        val second = ConversationMemoryIndexer.extractTerms(body)
        assertEquals(first, second)
        assertTrue(first.size <= 8)
        assertEquals("travel", first.first())
    }

    @Test fun ignoresNumericNoiseAndShortTokens() {
        val terms = ConversationMemoryIndexer.extractTerms("ok 123 45 x2 plan 2026")
        assertFalse(terms.contains("123"))
        assertFalse(terms.contains("45"))
        assertFalse(terms.contains("ok"))
        assertTrue(terms.contains("plan"))
    }
}
