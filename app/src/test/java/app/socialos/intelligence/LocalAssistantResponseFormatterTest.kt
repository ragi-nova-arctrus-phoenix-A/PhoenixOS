package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAssistantResponseFormatterTest {

    @Test fun neverRendersLiteRtThoughtChannel() {
        assertEquals(
            "The evidence supports this conclusion.",
            LocalAssistantResponseFormatter.visibleMessage(
                contentText = "The evidence supports this conclusion.",
                channels = mapOf("thought" to "Private multi-step reasoning must remain hidden.")
            )
        )
    }

    @Test fun cumulativeContentHidesThoughtMarkersSplitAcrossChunks() {
        val streamed = StringBuilder()
        streamed.append("<thi")
        assertEquals("", LocalAssistantResponseFormatter.visibleMessage(streamed.toString(), emptyMap()))
        streamed.append("nk>private analysis")
        assertEquals("", LocalAssistantResponseFormatter.visibleMessage(streamed.toString(), emptyMap()))
        streamed.append("</think>Final answer.")
        assertEquals("Final answer.", LocalAssistantResponseFormatter.visibleMessage(streamed.toString(), emptyMap()))
    }

    @Test fun hidesThinkingContentUntilTheFinalAnswerArrives() {
        assertEquals("", LocalAssistantResponseFormatter.visibleAnswer("<think>Let me compare the evidence"))
        assertEquals(
            "The older message confirms the plan.",
            LocalAssistantResponseFormatter.format("<think>private reasoning</think>The older message confirms the plan.")
        )
    }

    @Test fun hidesThoughtBlocksEvenWhenTheStreamIsCollectedInSeparateChunks() {
        val streamed = StringBuilder()
        streamed.append("<thi")
        assertEquals("", LocalAssistantResponseFormatter.visibleAnswer(streamed.toString()))
        streamed.append("nk>private analysis")
        assertEquals("", LocalAssistantResponseFormatter.visibleAnswer(streamed.toString()))
        streamed.append("</think>Final answer.")
        assertEquals("Final answer.", LocalAssistantResponseFormatter.format(streamed.toString()))
    }

    @Test fun doesNotExposeAnUnclosedThoughtBlockAtEndOfGeneration() {
        assertEquals("Visible preface", LocalAssistantResponseFormatter.format("Visible preface<think>unfinished private reasoning"))
    }

    @Test fun normalizesLineEndingsAndExcessiveWhitespaceWithoutJoiningWords() {
        val formatted = LocalAssistantResponseFormatter.format(
            "assistant: Hello   there.  \r\n\r\n\r\n- First item\r\n- Second item"
        )
        assertEquals("Hello there.\n\n• First item\n• Second item", formatted)
    }

    @Test fun removesWhitespaceBeforePunctuation() {
        assertEquals(
            "That sounds good, thank you!",
            LocalAssistantResponseFormatter.format("That sounds good , thank you !")
        )
    }

    @Test fun preservesOrdinaryEnglishHindiAndHinglishSpacing() {
        val text = "We can meet tomorrow. कल मिलते हैं। Kal milte hain."
        assertEquals(text, LocalAssistantResponseFormatter.format(text))
        assertFalse(LocalAssistantResponseFormatter.needsSpacingRepair(text))
    }

    @Test fun detectsSeverelyJoinedWordsForOneReadabilityRetry() {
        val malformed = "Thisisaverylongresponsewithmanywordsjoinedtogetherwithoutanyspacesanditkeepsgoinguntilthereadercannotunderstandtheanswerproperlybecauseeverywordisconnected"
        assertTrue(LocalAssistantResponseFormatter.needsSpacingRepair(malformed))
    }

    @Test fun doesNotTreatShortTextOrCodeAsMalformedProse() {
        assertFalse(LocalAssistantResponseFormatter.needsSpacingRepair("hello"))
        assertFalse(LocalAssistantResponseFormatter.needsSpacingRepair("fun main() { println(\"hello world\") } ```"))
    }

    @Test fun trimsAssistantRolePrefixAndKeepsParagraphBreaks() {
        assertEquals(
            "First paragraph.\n\nSecond paragraph.",
            LocalAssistantResponseFormatter.format("assistant: First paragraph.\n\nSecond paragraph.")
        )
    }
}
