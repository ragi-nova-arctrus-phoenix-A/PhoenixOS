package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalReplyParserTest {
    @Test fun parsesThreeLabelledOptionsInExpectedOrder() {
        val parsed = LocalReplyParser.parse(
            "NATURAL: Sounds good.\nFRIENDLY: Sure! 😊\nTHOUGHTFUL: Let me check and get back to you."
        )
        assertEquals(listOf(ReplyStyle.NATURAL, ReplyStyle.FRIENDLY, ReplyStyle.THOUGHTFUL), parsed.map { it.style })
        assertEquals("Sounds good.", parsed[0].text)
        assertEquals("Sure! 😊", parsed[1].text)
    }

    @Test fun acceptsMarkdownAndNumberedHeadingsAndMultilineBodies() {
        val parsed = LocalReplyParser.parse(
            "**NATURAL:**\nThat works for me.\n1. **FRIENDLY:** Happy to!\n### THOUGHTFUL:\nI would like to think it through."
        )
        assertEquals(3, parsed.size)
        assertEquals("That works for me.", parsed[0].text)
        assertEquals("Happy to!", parsed[1].text)
        assertEquals("I would like to think it through.", parsed[2].text)
    }

    @Test fun ignoresMarkdownCodeFenceMarkersAroundThreeValidOptions() {
        val parsed = LocalReplyParser.parse(
            "```text\nNATURAL: Sounds good.\nFRIENDLY: Absolutely!\nTHOUGHTFUL: Let me consider it.\n```"
        )

        assertEquals(3, parsed.size)
        assertEquals("Sounds good.", parsed[0].text)
        assertTrue(parsed.none { it.text.contains("```") })
    }

    @Test fun ignoresTildeMarkdownCodeFenceMarkersToo() {
        val parsed = LocalReplyParser.parse(
            "~~~text\nNATURAL: Sounds good.\nFRIENDLY: Absolutely!\nTHOUGHTFUL: Let me consider it.\n~~~"
        )

        assertEquals(3, parsed.size)
        assertEquals("Sounds good.", parsed[0].text)
    }

    @Test fun stillRejectsExtraOptionsInsideMarkdownCodeFences() {
        val parsed = LocalReplyParser.parse(
            "```text\nNATURAL: First.\nFRIENDLY: Second.\nTHOUGHTFUL: Third.\nFOURTH: Extra.\n```"
        )

        assertTrue(parsed.isEmpty())
    }

    @Test fun rejectsMissingOrEmptyOptionsInsteadOfMislabelingThem() {
        assertTrue(LocalReplyParser.parse("NATURAL: Hi\nFRIENDLY: Hello").isEmpty())
        assertTrue(LocalReplyParser.parse("NATURAL:\nFRIENDLY: Hello\nTHOUGHTFUL: Okay").isEmpty())
        assertTrue(LocalReplyParser.parse("").isEmpty())
    }

    @Test fun rejectsDuplicateOptionHeadingsInsteadOfCombiningTwoReplies() {
        val parsed = LocalReplyParser.parse(
            "NATURAL: First answer.\nFRIENDLY: Friendly answer.\nNATURAL: Replacement answer.\nTHOUGHTFUL: Careful answer."
        )
        assertTrue(parsed.isEmpty())
    }

    @Test fun rejectsUnexpectedFourthLabelInsteadOfAppendingItToThoughtfulReply() {
        val parsed = LocalReplyParser.parse(
            "NATURAL: First.\nFRIENDLY: Second.\nTHOUGHTFUL: Third.\nFOURTH: Unrequested extra option."
        )
        assertTrue(parsed.isEmpty())
    }

    @Test fun rejectsTitleCaseNumberedExtraOption() {
        val parsed = LocalReplyParser.parse(
            "NATURAL: First.\nFRIENDLY: Second.\nTHOUGHTFUL: Third.\nOption 4: Unrequested extra option."
        )
        assertTrue(parsed.isEmpty())
    }

    @Test fun rejectsMultiDigitNumberedExtraOptions() {
        listOf(10, 42, 100).forEach { optionNumber ->
            val parsed = LocalReplyParser.parse(
                "NATURAL: First.\nFRIENDLY: Second.\nTHOUGHTFUL: Third.\nOption $optionNumber: Unrequested extra option."
            )
            assertTrue("Option $optionNumber must be rejected", parsed.isEmpty())
        }
    }

    @Test fun rejectsUnpunctuatedAndWordBasedExtraHeadings() {
        val extraHeadings = listOf("Option 10", "Fourth option:", "Fifth option - extra", "Alternative 2:")
        extraHeadings.forEach { heading ->
            val parsed = LocalReplyParser.parse(
                "NATURAL: First.\nFRIENDLY: Second.\nTHOUGHTFUL: Third.\n$heading"
            )
            assertTrue("$heading must be rejected", parsed.isEmpty())
        }
    }

    @Test fun rejectsWrittenOutHigherOptionNumbers() {
        val extraHeadings = listOf("Option seven:", "Option eight:", "Option ten:", "Seventh option:")
        extraHeadings.forEach { heading ->
            val parsed = LocalReplyParser.parse(
                "NATURAL: First.\nFRIENDLY: Second.\nTHOUGHTFUL: Third.\n$heading"
            )
            assertTrue("$heading must be rejected", parsed.isEmpty())
        }
    }

    @Test fun rejectsEveryNumberedChoiceEvenWhenItLooksLikeAnExpectedOption() {
        val extraHeadings = listOf(
            "Option 1:", "Option 2:", "Option 3:", "Option 11:",
            "Choice #4:", "Choice three:", "Third option:"
        )
        extraHeadings.forEach { heading ->
            val parsed = LocalReplyParser.parse(
                "NATURAL: First.\nFRIENDLY: Second.\nTHOUGHTFUL: Third.\n$heading"
            )
            assertTrue("$heading must be rejected", parsed.isEmpty())
        }
    }

    @Test fun rejectsOversizedRawModelOutputBeforeParsing() {
        val oversized = "NATURAL: " + "x".repeat(12_001)
        assertTrue(LocalReplyParser.parse(oversized).isEmpty())
    }

    @Test fun acceptsCompleteOutputAtTheParserSizeLimit() {
        val natural = "x".repeat(11_950)
        val raw = "NATURAL: $natural\nFRIENDLY: Hi\nTHOUGHTFUL: Okay"
        assertEquals(3, LocalReplyParser.parse(raw).size)
    }

    @Test fun rejectsRepeatedReplyBodiesDespitePunctuationAndCaseDifferences() {
        val parsed = LocalReplyParser.parse(
            "NATURAL: Sounds good.\nFRIENDLY: sounds, GOOD!\nTHOUGHTFUL: SOUNDS GOOD?"
        )

        assertTrue(parsed.isEmpty())
    }

    @Test fun rejectsWhenOnlyTwoOfTheThreeReplyBodiesAreDuplicates() {
        val parsed = LocalReplyParser.parse(
            "NATURAL: I can do that.\nFRIENDLY: I can do that!\nTHOUGHTFUL: Let me check first."
        )

        assertTrue(parsed.isEmpty())
    }

    @Test fun rejectsDuplicatesHiddenByUnicodeCompatibilityAndFormatCharacters() {
        val parsed = LocalReplyParser.parse(
            "NATURAL: Okay.\nFRIENDLY: O\u200BＫＡＹ!\nTHOUGHTFUL: Let's think first."
        )

        assertTrue(parsed.isEmpty())
    }

    @Test fun keepsDistinctEmojiOnlyReplyAlternatives() {
        val parsed = LocalReplyParser.parse(
            "NATURAL: 😊\nFRIENDLY: 😄\nTHOUGHTFUL: ❤️"
        )

        assertEquals(3, parsed.size)
        assertEquals(listOf("😊", "😄", "❤️"), parsed.map { it.text })
    }

    @Test fun ignoresUnlabelledPreamble() {
        val parsed = LocalReplyParser.parse(
            "Here are three options:\nNATURAL: Okay.\nFRIENDLY: Sounds great!\nTHOUGHTFUL: Let me consider that."
        )
        assertEquals(3, parsed.size)
        assertEquals("Okay.", parsed.first().text)
    }
    @Test fun rejectsDevanagariRepliesBecauseBothSupportedModesUseLatinScript() {
        val parsed = LocalReplyParser.parse(
            "NATURAL: नमस्ते।\\nFRIENDLY: कैसे हो?\\nTHOUGHTFUL: ठीक है।"
        )

        assertTrue(parsed.isEmpty())
    }

    @Test fun rejectsMixedLatinAndDevanagariReplyBodies() {
        val parsed = LocalReplyParser.parse(
            "NATURAL: Hey, कैसे हो?\\nFRIENDLY: Sounds good!\\nTHOUGHTFUL: Let me think."
        )

        assertTrue(parsed.isEmpty())
    }

}
