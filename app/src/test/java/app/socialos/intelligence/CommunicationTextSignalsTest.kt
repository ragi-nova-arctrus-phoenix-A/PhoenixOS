package app.socialos.intelligence

import java.text.Normalizer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunicationTextSignalsTest {
    @Test
    fun recognizesEnglishHindiAndHinglishGreetings() {
        assertTrue(CommunicationTextSignals.isGreeting("Hello there!"))
        assertTrue(CommunicationTextSignals.isGreeting("नमस्ते, कैसे हो?"))
        assertTrue(CommunicationTextSignals.isGreeting("Namaste, kaise ho?"))
    }

    @Test
    fun normalizesDecomposedUnicodeBeforeGreetingDetection() {
        val decomposed = Normalizer.normalize("नमस्ते, कैसे हो?", Normalizer.Form.NFD)
        assertTrue(CommunicationTextSignals.isGreeting(decomposed))
    }

    @Test
    fun doesNotTreatWordsBeginningWithGreetingLettersAsGreetings() {
        assertFalse(CommunicationTextSignals.isGreeting("history is interesting"))
        assertFalse(CommunicationTextSignals.isGreeting("high hopes for tomorrow"))
    }
}
