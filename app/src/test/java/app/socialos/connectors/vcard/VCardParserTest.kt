package app.socialos.connectors.vcard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VCardParserTest {
    @Test fun parsesVCard40NamesPhonesEmailsAndOrganization() {
        val cards = VCardParser.parse(
            """BEGIN:VCARD
VERSION:4.0
FN:Jane Doe
TEL;TYPE=cell:+1-555-0100
EMAIL;TYPE=work:Jane@Example.com
ORG:Example Labs
NOTE:Friend from college
END:VCARD"""
        )
        assertEquals(1, cards.size)
        assertEquals("Jane Doe", cards[0].displayName)
        assertEquals(listOf("+1-555-0100"), cards[0].phoneNumbers)
        assertEquals(listOf("jane@example.com"), cards[0].emailAddresses)
        assertEquals("Example Labs", cards[0].organization)
        assertEquals("Friend from college", cards[0].notes)
    }

    @Test fun unfoldsLinesAndUnescapesValues() {
        val card = VCardParser.parse(
            """BEGIN:VCARD
VERSION:3.0
FN:Jane\, A. Doe
NOTE:First line\nsecond line
TEL:+1-555-
 0100
END:VCARD"""
        ).single()
        assertEquals("Jane, A. Doe", card.displayName)
        assertEquals("First line\nsecond line", card.notes)
        assertEquals("+1-555-0100", card.phoneNumbers.single())
    }

    @Test fun supportsStructuredNameWhenFormattedNameIsAbsent() {
        val card = VCardParser.parse(
            """BEGIN:VCARD
VERSION:3.0
N:Doe;Jane;Ann;;
END:VCARD"""
        ).single()
        assertEquals("Jane Doe Ann", card.displayName)
    }

    @Test fun multipleCardsAreParsedAndDuplicateIdentitiesAreCollapsed() {
        val cards = VCardParser.parse(
            """BEGIN:VCARD
FN:Jane
EMAIL:jane@example.com
END:VCARD
BEGIN:VCARD
FN:Jane Duplicate
EMAIL:jane@example.com
END:VCARD
BEGIN:VCARD
FN:Sam
TEL:5551234
END:VCARD"""
        )
        assertEquals(2, cards.size)
    }

    @Test fun rejectsMalformedAndOversizedInputs() {
        assertTrue(runCatching { VCardParser.parse("not a vcard") }.isFailure)
        assertTrue(runCatching { VCardParser.parse("x".repeat(VCardParser.MAX_INPUT_CHARACTERS + 1)) }.isFailure)
        assertTrue(runCatching { VCardParser.parse("BEGIN:VCARD\nFN:unfinished") }.isFailure)
    }

    @Test fun stableIdentityPrefersEmailThenPhoneThenName() {
        val email = VCardContact("A", listOf("123"), listOf("A@EXAMPLE.COM"), "", "")
        assertEquals("a@example.com", VCardParser.identityKey(email))
        val phone = VCardContact("A", listOf("+1 234"), emptyList(), "", "")
        assertEquals("1234", VCardParser.identityKey(phone))
        val name = VCardContact(" A ", emptyList(), emptyList(), "", "")
        assertEquals("a", VCardParser.identityKey(name))
    }
}
