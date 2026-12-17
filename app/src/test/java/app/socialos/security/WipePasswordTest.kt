package app.socialos.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WipePasswordTest {
    @Test
    fun passwordDerivationIsStableForTheSameSalt() {
        val first = WipePassword.derive("correct horse battery".toCharArray(), ByteArray(16) { it.toByte() })
        val second = WipePassword.derive("correct horse battery".toCharArray(), ByteArray(16) { it.toByte() })
        try {
            assertTrue(first.contentEquals(second))
        } finally {
            first.fill(0)
            second.fill(0)
        }
    }

    @Test
    fun passwordDerivationChangesWithPasswordAndSalt() {
        val salt = ByteArray(16) { it.toByte() }
        val expected = WipePassword.derive("correct horse battery".toCharArray(), salt)
        val wrongPassword = WipePassword.derive("incorrect horse battery".toCharArray(), salt)
        val wrongSalt = WipePassword.derive("correct horse battery".toCharArray(), ByteArray(16) { (it + 1).toByte() })
        try {
            assertFalse(expected.contentEquals(wrongPassword))
            assertFalse(expected.contentEquals(wrongSalt))
        } finally {
            expected.fill(0)
            wrongPassword.fill(0)
            wrongSalt.fill(0)
        }
    }
}
