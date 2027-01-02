package app.socialos

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseWipeConfirmationTest {
    @Test fun requiresExactUppercaseConfirmationPhrase() {
        assertTrue(isFullWipeConfirmationValid("ERASE"))
        assertFalse(isFullWipeConfirmationValid("erase"))
        assertFalse(isFullWipeConfirmationValid("ERASE "))
        assertFalse(isFullWipeConfirmationValid("DELETE"))
        assertFalse(isFullWipeConfirmationValid(""))
    }
}
