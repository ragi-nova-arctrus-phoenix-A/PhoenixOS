package app.socialos.intelligence

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonContextPreferenceTest {
    @Test fun defaultsToIncludingPersonContextUntilUserChangesTheSetting() {
        assertTrue(PersonContextPreference.decode(null))
    }

    @Test fun respectsExplicitDisableChoice() {
        assertFalse(PersonContextPreference.decode(false))
    }

    @Test fun respectsExplicitEnableChoice() {
        assertTrue(PersonContextPreference.decode(true))
    }
}
