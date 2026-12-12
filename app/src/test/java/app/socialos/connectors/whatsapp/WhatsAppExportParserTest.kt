package app.socialos.connectors.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppExportParserTest {
    @Test
    fun parsesAndroidTwelveHourExportAndMultilineBody() {
        val text = """
            13/12/26, 9:41 pm - Contact A: First line
            second line
            13/12/26, 9:42 pm - Contact B: Reply
        """.trimIndent()

        val messages = WhatsAppExportParser.parse(text)

        assertEquals(2, messages.size)
        assertEquals("Contact A", messages[0].sender)
        assertEquals("First line\nsecond line", messages[0].body)
        assertEquals("Contact B", messages[1].sender)
        assertTrue(messages[1].timestampMillis > messages[0].timestampMillis)
    }

    @Test
    fun parsesIosBracketedTimestamp() {
        val text = "[13/12/26, 9:41:02 PM] Contact A: Hello from iOS"
        val messages = WhatsAppExportParser.parse(text)

        assertEquals(1, messages.size)
        assertEquals("Contact A", messages.single().sender)
        assertEquals("Hello from iOS", messages.single().body)
    }

    @Test
    fun parsesTwentyFourHourTimestamp() {
        val messages = WhatsAppExportParser.parse(
            "13/12/2026, 21:41 - Contact A: Evening"
        )

        assertEquals(1, messages.size)
        assertEquals("Evening", messages.single().body)
    }

    @Test
    fun normalisesUnicodeSpacesAndDirectionMarks() {
        val text = "13/12/26,\u202F9:41 pm - Contact A: Hello\u200E"
        val messages = WhatsAppExportParser.parse(text)

        assertEquals(1, messages.size)
        assertEquals("Hello", messages.single().body)
    }

    @Test
    fun returnsNoMessagesForUnrecognisedText() {
        assertTrue(WhatsAppExportParser.parse("This is not a chat export").isEmpty())
    }
}
