package app.socialos.connectors.androidsms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidSmsBackupParserTest {
    @Test fun parsesIncomingAndSentSmsAndUnescapesXmlEntities() {
        val result = AndroidSmsBackupParser.parse(
            """<?xml version="1.0"?><smses count="2">
                <sms address="+919876543210" date="1700000000000" type="1" body="Hello &amp; welcome"/>
                <sms address="+919876543210" date="1700000001000" type="2" body="Thanks &lt;3"/>
            </smses>"""
        )
        assertEquals(2, result.messages.size)
        assertEquals("Hello & welcome", result.messages[0].body)
        assertFalse(result.messages[0].isOutgoing)
        assertEquals("Thanks <3", result.messages[1].body)
        assertTrue(result.messages[1].isOutgoing)
        assertEquals("+919876543210", result.messages[0].address)
    }

    @Test fun skipsDraftFailedAndMmsRecordsWithoutClaimingToImportThem() {
        val result = AndroidSmsBackupParser.parse(
            """<smses>
                <sms address="12345" date="1700000000000" type="1" body="Inbox"/>
                <sms address="12345" date="1700000001000" type="3" body="Draft"/>
                <sms address="12345" date="1700000002000" type="5" body="Failed"/>
                <mms address="12345" date="1700000003000" msg_box="1"/>
            </smses>"""
        )
        assertEquals(1, result.messages.size)
        assertEquals(2, result.ignoredRecordCount)
    }

    @Test fun ignoresMalformedSmsRowsButKeepsValidRows() {
        val result = AndroidSmsBackupParser.parse(
            """<smses>
                <sms address="" date="1700000000000" type="1" body="No address"/>
                <sms address="12345" date="bad" type="1" body="Bad date"/>
                <sms address="12345" date="1700000002000" type="1" body="Valid"/>
            </smses>"""
        )
        assertEquals(1, result.messages.size)
        assertEquals(2, result.ignoredRecordCount)
    }

    @Test fun rejectsWrongRootAndDoctypePayloads() {
        assertTrue(runCatching { AndroidSmsBackupParser.parse("<messages/>") }.isFailure)
        assertTrue(runCatching {
            AndroidSmsBackupParser.parse("""<!DOCTYPE smses [<!ENTITY x SYSTEM "file:///etc/passwd">]><smses>&x;</smses>""")
        }.isFailure)
    }

    @Test fun addressNormalisationSupportsStableThreadGroupingAcrossFormattingChanges() {
        assertEquals(
            AndroidSmsBackupParser.normalizedAddress("+91 98765-43210"),
            AndroidSmsBackupParser.normalizedAddress("+919876543210")
        )
        assertEquals("service", AndroidSmsBackupParser.normalizedAddress(" Service "))
    }

    @Test fun rejectsExportsWithNoSupportedSmsRows() {
        assertTrue(runCatching {
            AndroidSmsBackupParser.parse("""<smses><sms address="12345" date="1" type="3" body="Draft"/></smses>""")
        }.isFailure)
    }

    @Test fun parsesOnlyDirectChildSmsRecordsLikeTheOriginalArchiveContract() {
        val result = AndroidSmsBackupParser.parse(
            """<smses>
                <thread><sms address="99999" date="1700000000000" type="1" body="Nested row"/></thread>
                <sms address="12345" date="1700000001000" type="1" body="Direct row"/>
            </smses>"""
        )

        assertEquals(1, result.messages.size)
        assertEquals("Direct row", result.messages.single().body)
    }

    @Test fun rejectsExportsBeyondTheXmlCharacterLimitBeforeParsing() {
        val oversized = "<smses>" + " ".repeat(AndroidSmsBackupParser.MAX_XML_CHARACTERS) + "</smses>"
        assertTrue(runCatching { AndroidSmsBackupParser.parse(oversized) }.isFailure)
    }
}
