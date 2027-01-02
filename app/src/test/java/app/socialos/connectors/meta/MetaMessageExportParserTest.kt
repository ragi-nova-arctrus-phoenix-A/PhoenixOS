package app.socialos.connectors.meta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetaMessageExportParserTest {
    @Test fun parsesInstagramThreadMessagesAndParticipants() {
        val parsed = MetaMessageExportParser.parse(
            """{
              "title":"Project chat",
              "participants":[{"name":"Alex"},{"name":"Raghu"}],
              "messages":[
                {"sender_name":"Alex","timestamp_ms":1700000001000,"content":"Hello"},
                {"sender_name":"Raghu","timestamp_ms":1700000002000,"content":"Hi back"}
              ]
            }""",
            "message_1"
        )
        assertEquals("Project chat", parsed.title)
        assertEquals(listOf("Alex", "Raghu"), parsed.participants)
        assertEquals(2, parsed.messages.size)
        assertEquals("Hello", parsed.messages.first().body)
    }

    @Test fun skipsUnsentAttachmentOnlyAndMalformedRows() {
        val parsed = MetaMessageExportParser.parse(
            """{"messages":[
              {"sender_name":"Alex","timestamp_ms":1700000000000,"content":"Keep"},
              {"sender_name":"Alex","timestamp_ms":1700000001000,"content":"Removed","is_unsent":true},
              {"sender_name":"Alex","timestamp_ms":1700000002000,"photos":[{"uri":"photo.jpg"}]},
              {"sender_name":"","timestamp_ms":1700000003000,"content":"No sender"}
            ]}""",
            "thread"
        )
        assertEquals(1, parsed.messages.size)
        assertEquals(3, parsed.skippedRecordCount)
    }

    @Test fun sortsMessagesAndPreservesLegitimateRepeatedRows() {
        val parsed = MetaMessageExportParser.parse(
            """{"messages":[
              {"sender_name":"B","timestamp_ms":1700000002000,"content":"Second"},
              {"sender_name":"A","timestamp_ms":1700000001000,"content":"First"},
              {"sender_name":"A","timestamp_ms":1700000001000,"content":"First"}
            ]}""",
            "thread"
        )
        assertEquals(3, parsed.messages.size)
        assertEquals(listOf("First", "First", "Second"), parsed.messages.map { it.body })
    }

    @Test fun rejectsInvalidRootAndOversizedOrExcessiveExports() {
        assertTrue(runCatching { MetaMessageExportParser.parse("[]", "thread") }.isFailure)
        assertTrue(runCatching { MetaMessageExportParser.parse("x".repeat(MetaMessageExportParser.MAX_JSON_CHARACTERS + 1), "thread") }.isFailure)
        assertTrue(runCatching { MetaMessageExportParser.parse("""{"messages":[]}""", "thread") }.isFailure)
    }

    @Test fun skipsObjectsAndNumbersInsteadOfCoercingThemIntoSenderOrMessageText() {
        val parsed = MetaMessageExportParser.parse(
            """{"participants":[{"name":"Alex"},{"name":{"unexpected":"object"}},{"name":42}],"messages":[
              {"sender_name":"Alex","timestamp_ms":1700000000000,"content":"Valid"},
              {"sender_name":{"unexpected":"object"},"timestamp_ms":1700000001000,"content":"Object sender"},
              {"sender_name":"Alex","timestamp_ms":1700000002000,"content":{"unexpected":"object"}},
              {"sender_name":"Alex","timestamp_ms":1700000003000,"content":42}
            ]}""",
            "thread"
        )

        assertEquals(listOf("Alex"), parsed.participants)
        assertEquals(1, parsed.messages.size)
        assertEquals("Valid", parsed.messages.single().body)
        assertEquals(3, parsed.skippedRecordCount)
    }

    @Test fun skipsInvalidTimestampTypesAndKeepsNumericStringCompatibility() {
        val parsed = MetaMessageExportParser.parse(
            """{"messages":[
              {"sender_name":"Alex","timestamp_ms":1700000000000,"content":"Numeric"},
              {"sender_name":"Alex","timestamp_ms":"1700000001000","content":"String"},
              {"sender_name":"Alex","timestamp_ms":{"value":1700000002000},"content":"Object"}
            ]}""",
            "thread"
        )

        assertEquals(2, parsed.messages.size)
        assertEquals(1, parsed.skippedRecordCount)
    }

    @Test fun usesFallbackTitleWhenExportTitleIsNotAString() {
        val parsed = MetaMessageExportParser.parse(
            """{"title":{"unexpected":"object"},"messages":[
              {"sender_name":"Alex","timestamp_ms":1700000000000,"content":"Hello"}
            ]}""",
            "message_1"
        )
        assertEquals("message_1", parsed.title)
    }

    @Test fun usesFilenameWhenThreadTitleIsMissing() {
        val parsed = MetaMessageExportParser.parse(
            """{"messages":[{"sender_name":"Alex","timestamp_ms":1700000000000,"content":"Hello"}]}""",
            "message_1"
        )
        assertEquals("message_1", parsed.title)
    }

    @Test fun rejectsFractionalAndOutOfRangeTimestampsWithoutTruncating() {
        val parsed = MetaMessageExportParser.parse(
            """{"messages":[
              {"sender_name":"Alex","timestamp_ms":1700000000000,"content":"Valid integer"},
              {"sender_name":"Alex","timestamp_ms":1.7E12,"content":"Valid exponent"},
              {"sender_name":"Alex","timestamp_ms":1700000000000.5,"content":"Fractional number"},
              {"sender_name":"Alex","timestamp_ms":"1700000000000.5","content":"Fractional string"},
              {"sender_name":"Alex","timestamp_ms":9223372036854775808,"content":"Out of range"}
            ]}""",
            "thread"
        )

        assertEquals(2, parsed.messages.size)
        assertEquals(listOf("Valid integer", "Valid exponent"), parsed.messages.map { it.body })
        assertEquals(3, parsed.skippedRecordCount)
    }
    @Test fun detectsInstagramAndMessengerFromExportPathsWithoutUserSelection() {
        assertEquals(
            "Instagram",
            inferMetaExportPlatform("your_instagram_activity/messages/inbox/alex/thread_1.json", true)
        )
        assertEquals(
            "Facebook Messenger",
            inferMetaExportPlatform("your_facebook_activity/messages/inbox/alex/message_1.json", true)
        )
        assertEquals(
            "Facebook Messenger",
            inferMetaExportPlatform("messages/inbox/alex/message_1.json", true)
        )
    }

    @Test fun keepsAmbiguousIndividualJsonAsGenericMetaInsteadOfGuessing() {
        assertEquals("Meta export", inferMetaExportPlatform("message_1.json", false))
    }

}
