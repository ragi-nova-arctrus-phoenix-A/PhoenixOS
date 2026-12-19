package app.socialos.connectors.telegram

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramMessageExportParserTest {
    @Test fun parsesFullDesktopExportWithMultipleChats() {
        val parsed = TelegramMessageExportParser.parse(
            """{
              "chats":{"list":[
                {"id":101,"type":"personal_chat","name":"Alex","messages":[
                  {"id":1,"type":"message","date":"2024-01-01T10:00:00","date_unixtime":"1704103200","from":"Alex","text":"Hello"},
                  {"id":2,"type":"message","date_unixtime":"1704103260","from":"Me","text":"Hi"}
                ]},
                {"id":202,"type":"private_group","name":"Study group","messages":[
                  {"id":3,"type":"message","date_unixtime":"1704103320","from":"Sam","text":"Ready?"}
                ]}
              ]}
            }"""
        )

        assertEquals(2, parsed.chats.size)
        assertEquals("101", parsed.chats[0].chatId)
        assertEquals("Alex", parsed.chats[0].title)
        assertEquals(listOf("Alex", "Me"), parsed.chats[0].participants)
        assertEquals(2, parsed.chats[0].messages.size)
        assertEquals(1_704_103_200_000L, parsed.chats[0].messages.first().timestampMillis)
        assertEquals("Study group", parsed.chats[1].title)
    }

    @Test fun parsesSingleChatAndTelegramRichTextArray() {
        val parsed = TelegramMessageExportParser.parse(
            """{
              "id":303,"type":"personal_chat","name":"Mira",
              "messages":[
                {"type":"message","date_unixtime":"1704103200","from":"Mira",
                 "text":["Hi ",{"type":"bold","text":"there"},"!"]}
              ]
            }""",
            "fallback"
        )

        assertEquals(1, parsed.chats.size)
        assertEquals("Mira", parsed.chats.single().title)
        assertEquals("Hi there!", parsed.chats.single().messages.single().body)
    }

    @Test fun fallsBackToIsoDateAndCreatesStableIdWhenChatIdIsMissing() {
        val json = """{"name":"No id","messages":[
          {"type":"message","date":"2024-01-01T10:00:00","from":"Alex","text":"Hello"}
        ]}"""
        val first = TelegramMessageExportParser.parse(json).chats.single()
        val second = TelegramMessageExportParser.parse(json).chats.single()

        assertEquals(1_704_103_200_000L, first.messages.single().timestampMillis)
        assertEquals(first.chatId, second.chatId)
        assertTrue(first.chatId.startsWith("local-"))
    }

    @Test fun skipsServiceMediaOnlyMalformedAndInvalidRows() {
        val parsed = TelegramMessageExportParser.parse(
            """{"id":1,"name":"chat","messages":[
              {"type":"message","date_unixtime":"1704103200","from":"Alex","text":"Keep"},
              {"type":"service","date_unixtime":"1704103210","from":"Alex","text":"joined"},
              {"type":"message","date_unixtime":"1704103220","from":"Alex","photo":"photo.jpg"},
              {"type":"message","date_unixtime":"bad","from":"Alex","text":"bad time"},
              {"type":"message","date_unixtime":"1704103240","from":"Alex","text":{"unexpected":"object"}},
              null
            ]}"""
        )

        assertEquals(1, parsed.chats.single().messages.size)
        assertEquals(5, parsed.skippedRecordCount)
        assertEquals("Keep", parsed.chats.single().messages.single().body)
    }

    @Test fun deduplicatesAndSortsMessages() {
        val parsed = TelegramMessageExportParser.parse(
            """{"id":1,"name":"chat","messages":[
              {"type":"message","date_unixtime":"1704103260","from":"B","text":"Second"},
              {"type":"message","date_unixtime":"1704103200","from":"A","text":"First"},
              {"type":"message","date_unixtime":"1704103200","from":"A","text":"First"}
            ]}"""
        )

        assertEquals(2, parsed.chats.single().messages.size)
        assertEquals(listOf("First", "Second"), parsed.chats.single().messages.map { it.body })
        assertEquals(1, parsed.skippedRecordCount)
    }

    @Test fun rejectsInvalidRootsEmptyChatsAndOversizedExports() {
        assertTrue(runCatching { TelegramMessageExportParser.parse("[]") }.isFailure)
        assertTrue(runCatching { TelegramMessageExportParser.parse("""{"messages":[]}""") }.isFailure)
        assertTrue(
            runCatching {
                TelegramMessageExportParser.parse("x".repeat(TelegramMessageExportParser.MAX_JSON_CHARACTERS + 1))
            }.isFailure
        )
    }

    @Test fun rejectsTooManyRawRecordsRatherThanOnlyCountingValidMessages() {
        val message = """{"type":"service","date_unixtime":"1704103200","from":"Alex","text":"joined"}"""
        val json = """{"id":1,"name":"chat","messages":[${(0 until (TelegramMessageExportParser.MAX_MESSAGES_TOTAL + 1)).joinToString(",") { message }}]}"""
        assertTrue(runCatching { TelegramMessageExportParser.parse(json) }.isFailure)
    }

    @Test fun rejectsChatsWithTooManyDistinctSenders() {
        val messages = (0..100).joinToString(",") { index ->
            """{"type":"message","date_unixtime":"1704103200","from":"Sender $index","text":"Hello $index"}"""
        }
        val json = """{"id":1,"name":"chat","messages":[$messages]}"""
        assertTrue(runCatching { TelegramMessageExportParser.parse(json) }.isFailure)
    }
}
