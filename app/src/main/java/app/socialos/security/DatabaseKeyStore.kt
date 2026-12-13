package app.socialos.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class DatabaseKeyUnavailableException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)

/** Wraps a random SQLCipher passphrase with an Android Keystore AES-GCM key. */
object DatabaseKeyStore {
    private const val PREFS = "phoenixos_secure"
    private const val VALUE = "wrapped_db_key"
    private const val ALIAS = "phoenixos_db_wrapping_key"

    fun getOrCreatePassphrase(context: Context): ByteArray {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val wrapped = prefs.getString(VALUE, null)
        if (wrapped != null) {
            // Never create a replacement wrapping key when encrypted database material
            // already exists. A replacement key cannot decrypt the user's old passphrase.
            val existingKey = try {
                getExistingAesKey()
            } catch (error: Exception) {
                throw DatabaseKeyUnavailableException(
                    "PhoenixOS could not access the existing encryption key. Your encrypted archive has not been reset. Do not clear app storage or reinstall; restore access to the original device/key or use a verified backup.",
                    error
                )
            } ?: throw DatabaseKeyUnavailableException(
                "PhoenixOS found encrypted database settings but the original Android Keystore key is missing. Your archive has not been reset. Do not clear app storage or reinstall; recovery requires the original key or a verified backup."
            )
            return try {
                decrypt(Base64.decode(wrapped, Base64.NO_WRAP), existingKey)
            } catch (error: Exception) {
                throw DatabaseKeyUnavailableException(
                    "PhoenixOS could not unlock the existing encrypted archive. It has not created a replacement database. Keep app data intact and use the recovery process rather than clearing storage.",
                    error
                )
            }
        }

        if (context.getDatabasePath("phoenixos.db").exists()) {
            throw DatabaseKeyUnavailableException(
                "PhoenixOS found an existing encrypted archive but its wrapped key record is missing. It will not generate a new key or overwrite the archive. Keep app data intact and use a verified backup/recovery process."
            )
        }

        val raw = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
        val encrypted = cipher.doFinal(raw)
        val combined = cipher.iv + encrypted
        check(prefs.edit().putString(VALUE, Base64.encodeToString(combined, Base64.NO_WRAP)).commit())
        return raw
    }

    private fun decrypt(combined: ByteArray, key: SecretKey): ByteArray {
        require(combined.size > 12) { "Encrypted database key data is incomplete." }
        val iv = combined.copyOfRange(0, 12)
        val ciphertext = combined.copyOfRange(12, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun getExistingAesKey(): SecretKey? {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return keyStore.getKey(ALIAS, null) as? SecretKey
    }

    private fun getOrCreateAesKey(): SecretKey {
        getExistingAesKey()?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }
}
