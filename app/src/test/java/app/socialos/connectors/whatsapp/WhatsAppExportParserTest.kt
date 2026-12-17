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
    @Test
    fun extractsExplicitWhatsAppAttachmentFilenamesWithoutClaimingMediaWasImported() {
        val text = "13/12/26, 9:41 pm - Contact A: IMG-20261213-WA0001.jpg (file attached)\n" +
            "13/12/26, 9:42 pm - Contact B: VID-20261213-WA0002.mp4 (file attached)"

        val messages = WhatsAppExportParser.parse(text)

        assertEquals(listOf("IMG-20261213-WA0001.jpg"), messages[0].attachmentFileNames)
        assertEquals(listOf("VID-20261213-WA0002.mp4"), messages[1].attachmentFileNames)
    }

    @Test
    fun extractsAttachmentNamesContainingUnicodeAndParentheses() {
        val text = "13/12/26, 9:41 pm - Contact A: 旅行照片 (1).jpg (file attached)\n" +
            "13/12/26, 9:42 pm - Contact B: résumé final.pdf (file attached)"

        val messages = WhatsAppExportParser.parse(text)

        assertEquals(listOf("旅行照片 (1).jpg"), messages[0].attachmentFileNames)
        assertEquals(listOf("résumé final.pdf"), messages[1].attachmentFileNames)
    }

    @Test
    fun capsAttachmentReferencesPerMessage() {
        val markers = (1..(WhatsAppExportParser.MAX_ATTACHMENT_REFERENCES_PER_MESSAGE + 5))
            .joinToString(" ") { "photo-$it.jpg (file attached)" }
        val messages = WhatsAppExportParser.parse("13/12/26, 9:41 pm - Contact A: $markers")

        assertEquals(WhatsAppExportParser.MAX_ATTACHMENT_REFERENCES_PER_MESSAGE, messages.single().attachmentFileNames.size)
    }

    @Test
    fun capsAttachmentReferencesAcrossTheEntireExport() {
        val count = WhatsAppExportParser.MAX_ATTACHMENT_REFERENCES_PER_EXPORT + 1
        val text = (1..count).joinToString("\\n") { index ->
            "13/12/26, 9:41 pm - Contact A: photo-$index.jpg (file attached)"
        }

        val messages = WhatsAppExportParser.parse(text)
        val extracted = messages.sumOf { it.attachmentFileNames.size }

        assertEquals(WhatsAppExportParser.MAX_ATTACHMENT_REFERENCES_PER_EXPORT, extracted)
    }

    @Test
    fun doesNotTreatOrdinaryTextAsAnAttachment() {
        val messages = WhatsAppExportParser.parse(
            "13/12/26, 9:41 pm - Contact A: I sent a photo yesterday"
        )
        assertTrue(messages.single().attachmentFileNames.isEmpty())
    }

}
