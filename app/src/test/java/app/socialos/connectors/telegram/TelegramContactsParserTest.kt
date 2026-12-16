package app.socialos.connectors.telegram

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramContactsParserTest {
    @Test fun importsOnlyContactNamesAndPhoneNumbers() {
        val result = TelegramContactsParser.parse(
            """{"about":"contacts","contacts":{"list":[
                {"first_name":"Asha","last_name":"Rao","phone_number":"+91 98765 43210","date_unixtime":"1"},
                {"first_name":"Dev","last_name":"","phone_number":"+1 202 555 0101"}
            ]}}"""
        )
        assertEquals(2, result.size)
        assertEquals("Asha Rao", result[0].displayName)
        assertEquals("+91 98765 43210", result[0].phoneNumber)
        assertEquals("919876543210", TelegramContactsParser.identityKey(result[0]))
    }

    @Test fun rejectsExportsContainingChatCollections() {
        val json = """{"contacts":{"list":[{"first_name":"A","phone_number":"+919876543210"}]},"chats":{"list":[{"messages":[{"text":"private"}]}]}}"""
        val error = runCatching { TelegramContactsParser.parse(json) }.exceptionOrNull()
        assertTrue(error?.message.orEmpty().contains("Export only the Contacts list"))
    }

    @Test fun rejectsExportsContainingLeftChatCollections() {
        val json = """{"contacts":{"list":[{"first_name":"A","phone_number":"+919876543210"}]},"left_chats":{"list":[]}}"""
        val error = runCatching { TelegramContactsParser.parse(json) }.exceptionOrNull()
        assertTrue(error?.message.orEmpty().contains("Export only the Contacts list"))
    }

    @Test fun ignoresFrequentContactRankingsAndMalformedRows() {
        val result = TelegramContactsParser.parse(
            """{"contacts":{"list":[
                {"first_name":"Asha","phone_number":"+919876543210"},
                {"first_name":"No phone"},
                {"first_name":"Duplicate","phone_number":"+91 98765 43210"},
                null
            ]},"frequent_contacts":{"list":[{"name":"Not imported","rating":100.0}]}}"""
        )
        assertEquals(1, result.size)
        assertEquals("Asha", result.single().displayName)
    }

    @Test fun enforcesInputAndContactBounds() {
        val oversized = " ".repeat(TelegramContactsParser.MAX_INPUT_CHARACTERS + 1)
        assertTrue(runCatching { TelegramContactsParser.parse(oversized) }.isFailure)
        val rows = (0..TelegramContactsParser.MAX_CONTACTS).joinToString(",") {
            """{"first_name":"Person${it}","phone_number":"+9198765${it.toString().padStart(5, '0')}"}"""
        }
        val json = """{"contacts":{"list":[$rows]}}"""
        assertTrue(runCatching { TelegramContactsParser.parse(json) }.isFailure)
    }
}
