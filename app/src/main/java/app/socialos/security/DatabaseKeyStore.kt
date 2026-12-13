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
    private const val PENDING_RESTORE_VALUE = "pending_restore_wrapped_db_key"
    private const val ALIAS = "phoenixos_db_wrapping_key"
    private const val PASSPHRASE_BYTES = 32
    private const val GCM_NONCE_BYTES = 12

    @Synchronized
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
                decryptBase64(wrapped, existingKey)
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

        val raw = ByteArray(PASSPHRASE_BYTES).also { java.security.SecureRandom().nextBytes(it) }
        try {
            val combined = encrypt(raw, getOrCreateAesKey())
            try {
                check(prefs.edit().putString(VALUE, Base64.encodeToString(combined, Base64.NO_WRAP)).commit())
            } finally {
                combined.fill(0)
            }
            return raw
        } catch (error: Throwable) {
            raw.fill(0)
            throw error
        }
    }

    /**
     * Stages a backup's SQLCipher passphrase without changing the active database key.
     * The active wrapped key and existing Keystore key must both be present and usable.
     * This is deliberately separate from database replacement; callers must not swap the
     * live database until a recoverable restore journal and rollback path are in place.
     */
    @Synchronized
    fun stageRestoredPassphrase(context: Context, passphrase: ByteArray) {
        require(passphrase.size == PASSPHRASE_BYTES) { "Unexpected SQLCipher passphrase length." }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        check(!prefs.contains(PENDING_RESTORE_VALUE)) {
            "A restore key is already staged; resolve or discard that restore before starting another."
        }
        val active = prefs.getString(VALUE, null)
            ?: throw DatabaseKeyUnavailableException("Cannot stage a restore without an existing active database key.")
        val key = getExistingAesKey()
            ?: throw DatabaseKeyUnavailableException("The existing Android Keystore wrapping key is unavailable.")
        val activePassphrase = try {
            decryptBase64(active, key)
        } catch (error: Exception) {
            throw DatabaseKeyUnavailableException("The current encrypted archive key could not be verified; restore staging was refused.", error)
        }
        try {
            require(activePassphrase.size == PASSPHRASE_BYTES) { "The current database key has an unexpected length." }
        } finally {
            activePassphrase.fill(0)
        }

        val staged = encrypt(passphrase, key)
        try {
            check(
                prefs.edit()
                    .putString(PENDING_RESTORE_VALUE, Base64.encodeToString(staged, Base64.NO_WRAP))
                    .commit()
            ) { "Could not persist the staged restore key." }
        } finally {
            staged.fill(0)
        }
    }

    /** Atomically promotes a previously staged key in SharedPreferences. */
    @Synchronized
    fun commitStagedRestoredPassphrase(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val staged = prefs.getString(PENDING_RESTORE_VALUE, null)
            ?: throw IllegalStateException("There is no staged restore key to commit.")
        val key = getExistingAesKey()
            ?: throw DatabaseKeyUnavailableException("The existing Android Keystore wrapping key is unavailable.")
        val verified = try {
            decryptBase64(staged, key)
        } catch (error: Exception) {
            throw DatabaseKeyUnavailableException("The staged restore key could not be authenticated.", error)
        }
        try {
            require(verified.size == PASSPHRASE_BYTES) { "The staged restore key has an unexpected length." }
            check(
                prefs.edit()
                    .putString(VALUE, staged)
                    .remove(PENDING_RESTORE_VALUE)
                    .commit()
            ) { "Could not commit the staged restore key." }
        } finally {
            verified.fill(0)
        }
    }

    /** Removes only the staged restore key; the active database key is left untouched. */
    @Synchronized
    fun discardStagedRestoredPassphrase(context: Context) {
        check(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(PENDING_RESTORE_VALUE)
                .commit()
        ) { "Could not discard the staged restore key." }
    }

    @Synchronized
    fun hasStagedRestoredPassphrase(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .contains(PENDING_RESTORE_VALUE)

    private fun encrypt(passphrase: ByteArray, key: SecretKey): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher.iv + cipher.doFinal(passphrase)
    }

    private fun decryptBase64(encoded: String, key: SecretKey): ByteArray {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        return try {
            decrypt(combined, key)
        } finally {
            combined.fill(0)
        }
    }

    private fun decrypt(combined: ByteArray, key: SecretKey): ByteArray {
        require(combined.size > GCM_NONCE_BYTES) { "Encrypted database key data is incomplete." }
        val iv = combined.copyOfRange(0, GCM_NONCE_BYTES)
        val ciphertext = combined.copyOfRange(GCM_NONCE_BYTES, combined.size)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.doFinal(ciphertext)
        } finally {
            iv.fill(0)
            ciphertext.fill(0)
        }
    }

    private fun getExistingAesKey(): SecretKey? {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return keyStore.getKey(ALIAS, null) as? SecretKey
    }

    private fun getOrCreateAesKey(): SecretKey {
        getExistingAesKey()?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
