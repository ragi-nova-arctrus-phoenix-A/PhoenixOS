package app.socialos.security

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Password gate for the deliberately destructive local-data wipe. */
object WipePassword {
    private const val PREFS = "phoenixos_wipe_guard"
    private const val SALT = "salt"
    private const val HASH = "hash"
    private const val ITERATIONS = 160_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16

    fun isConfigured(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.contains(SALT) && prefs.contains(HASH)
    }

    fun configure(context: Context, password: CharArray) {
        var salt: ByteArray? = null
        var derived: ByteArray? = null
        try {
            require(password.size in 8..128) { "Choose a password between 8 and 128 characters." }
            salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
            derived = derive(password, salt)
            val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString(HASH, Base64.encodeToString(derived, Base64.NO_WRAP))
                .commit()
            check(saved) { "Could not save the wipe password." }
        } finally {
            salt?.fill(0)
            derived?.fill(0)
            password.fill('\u0000')
        }
    }

    fun verify(context: Context, password: CharArray): Boolean {
        try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val saltText = prefs.getString(SALT, null) ?: return false
            val hashText = prefs.getString(HASH, null) ?: return false
            val salt = runCatching { Base64.decode(saltText, Base64.NO_WRAP) }.getOrNull() ?: return false
            val expected = runCatching { Base64.decode(hashText, Base64.NO_WRAP) }.getOrNull() ?: return false
            return try {
                val actual = derive(password, salt)
                try {
                    MessageDigest.isEqual(expected, actual)
                } finally {
                    actual.fill(0)
                }
            } finally {
                salt.fill(0)
                expected.fill(0)
            }
        } finally {
            password.fill('\u0000')
        }
    }

    fun clear(context: Context) {
        check(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()) {
            "Could not clear the wipe-password record."
        }
    }

    internal fun derive(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
