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
    @Test fun detectsKeycapEmojiSequences() {
        assertTrue(CommunicationTextSignals.containsEmoji("Press 1️⃣ to continue"))
    }

    @Test fun detectsEmojiVariationSelectorSymbols() {
        assertTrue(CommunicationTextSignals.containsEmoji("Copyright ©️"))
        assertTrue(CommunicationTextSignals.containsEmoji("Registered ®️"))
    }

    @Test fun plainTextSymbolsDoNotCountAsEmojiWithoutEmojiPresentation() {
        assertFalse(CommunicationTextSignals.containsEmoji("Copyright ©"))
        assertFalse(CommunicationTextSignals.containsEmoji("Registered ®"))
    }

    @Test fun detectsPictographsAndRegionalIndicatorFlags() {
        assertTrue(CommunicationTextSignals.containsEmoji("🙂"))
        assertTrue(CommunicationTextSignals.containsEmoji("🇮🇳"))
    }

    @Test fun detectsQuestionPunctuationAcrossScripts() {
        assertTrue(CommunicationTextSignals.containsQuestionMark("Coming?"))
        assertTrue(CommunicationTextSignals.containsQuestionMark("هل أنت هنا؟"))
        assertTrue(CommunicationTextSignals.containsQuestionMark("Really？"))
        assertTrue(CommunicationTextSignals.containsQuestionMark("¿Vienes mañana"))
    }

    @Test fun ordinaryTextWithoutQuestionPunctuationIsNotAQuestion() {
        assertFalse(CommunicationTextSignals.containsQuestionMark("See you tomorrow"))
    }

}
