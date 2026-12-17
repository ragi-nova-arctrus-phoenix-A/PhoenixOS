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
    fun extractsUnicodeAndParenthesizedAttachmentFilenames() {
        val messages = WhatsAppExportParser.parse(
            "13/12/26, 9:41 pm - Contact A: 旅行照片 (1).jpg (file attached)\n" +
                "13/12/26, 9:42 pm - Contact B: résumé final.pdf (file attached)"
        )

        assertEquals(listOf("旅行照片 (1).jpg"), messages[0].attachmentFileNames)
        assertEquals(listOf("résumé final.pdf"), messages[1].attachmentFileNames)
    }

    @Test
    fun stableMessageIdentityIgnoresOnlyExplicitAttachmentFilenames() {
        val first = "Look at this IMG-01.jpg (file attached)"
        val renamed = "Look at this IMG-99.jpg (file attached)"
        assertEquals(
            WhatsAppExportParser.stableMessageBodyForReconciliation(first),
            WhatsAppExportParser.stableMessageBodyForReconciliation(renamed)
        )
        assertEquals(
            "I sent a photo yesterday",
            WhatsAppExportParser.stableMessageBodyForReconciliation("I sent a photo yesterday")
        )
    }

    @Test
    fun doesNotTreatOrdinaryTextAsAnAttachment() {
        val messages = WhatsAppExportParser.parse(
            "13/12/26, 9:41 pm - Contact A: I sent a photo yesterday"
        )
        assertTrue(messages.single().attachmentFileNames.isEmpty())
    }


    @Test
    fun rejectsExportsAboveTheCharacterSafetyLimit() {
        val oversized = "x".repeat(WhatsAppExportParser.MAX_EXPORT_CHARACTERS + 1)
        val error = runCatching { WhatsAppExportParser.parse(oversized) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("20-million-character"))
    }

    @Test
    fun rejectsAnOversizedMessageInsteadOfSilentlyTruncatingIt() {
        val body = "x".repeat(WhatsAppExportParser.MAX_MESSAGE_BODY_CHARACTERS + 1)
        val export = "13/12/26, 9:41 pm - Contact A: $body"
        val error = runCatching { WhatsAppExportParser.parse(export) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("32,768-character"))
    }

    @Test
    fun capsAttachmentReferencesPerMessageWithoutDroppingTheMessage() {
        val markers = (1..(WhatsAppExportParser.MAX_ATTACHMENTS_PER_MESSAGE + 1))
            .joinToString(" ") { "photo-$it.jpg (file attached)" }
        val message = WhatsAppExportParser.parse("13/12/26, 9:41 pm - Contact A: $markers").single()
        assertEquals(WhatsAppExportParser.MAX_ATTACHMENTS_PER_MESSAGE, message.attachmentFileNames.size)
        assertTrue(message.body.contains("photo-65.jpg"))
    }

    @Test
    fun capsTotalAttachmentReferencesWithoutDroppingMessages() {
        val export = (1..157).joinToString("\n") { messageIndex ->
            val markers = (1..64).joinToString(" ") { attachmentIndex ->
                "photo-$messageIndex-$attachmentIndex.jpg (file attached)"
            }
            "13/12/26, 9:41 pm - Contact A: $markers"
        }
        val messages = WhatsAppExportParser.parse(export)
        assertEquals(157, messages.size)
        assertEquals(WhatsAppExportParser.MAX_TOTAL_ATTACHMENTS, messages.sumOf { it.attachmentFileNames.size })
        assertTrue(messages.last().body.contains("photo-157-64.jpg"))
    }

    @Test
    fun extractsUnicodeAttachmentFilenames() {
        val messages = WhatsAppExportParser.parse(
            "13/12/26, 9:41 pm - Contact A: फोटो-01.jpg (file attached)"
        )
        assertEquals(listOf("फोटो-01.jpg"), messages.single().attachmentFileNames)
    }

}
