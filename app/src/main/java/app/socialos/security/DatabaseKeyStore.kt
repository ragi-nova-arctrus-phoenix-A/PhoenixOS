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

/** Production facade for the app's one encrypted archive key namespace. */
object DatabaseKeyStore {
    private const val PREFS = "phoenixos_secure"
    private const val ALIAS = "phoenixos_db_wrapping_key"
    private const val DATABASE_NAME = "phoenixos.db"
    private val backend = DatabaseKeyStoreBackend(PREFS, ALIAS, DATABASE_NAME)

    fun getOrCreatePassphrase(context: Context): ByteArray = backend.getOrCreatePassphrase(context)
    fun stageRestoredPassphrase(context: Context, passphrase: ByteArray) = backend.stageRestoredPassphrase(context, passphrase)
    fun commitStagedRestoredPassphrase(context: Context) = backend.commitStagedRestoredPassphrase(context)
    fun discardStagedRestoredPassphrase(context: Context) = backend.discardStagedRestoredPassphrase(context)
    fun hasStagedRestoredPassphrase(context: Context): Boolean = backend.hasStagedRestoredPassphrase(context)
    fun deleteAfterDatabaseRemoval(context: Context) = backend.deleteAfterDatabaseRemoval(context)
}

/**
 * Key wrapping implementation parameterized by storage namespace.
 *
 * Production always uses the fixed namespace in [DatabaseKeyStore]. Instrumentation tests
 * can use the target app UID with unique preferences, database and Keystore aliases, avoiding
 * both the instrumentation package's storage restrictions and the installed app's real key.
 */
internal class DatabaseKeyStoreBackend(
    private val preferencesName: String,
    private val wrappingKeyAlias: String,
    private val databaseName: String
) {
    private companion object {
        const val VALUE = "wrapped_db_key"
        const val PENDING_RESTORE_VALUE = "pending_restore_wrapped_db_key"
        const val PASSPHRASE_BYTES = 32
        const val GCM_NONCE_BYTES = 12
    }

    @Synchronized
    fun getOrCreatePassphrase(context: Context): ByteArray {
        val prefs = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        val wrapped = prefs.getString(VALUE, null)
        if (wrapped != null) {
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

        if (context.getDatabasePath(databaseName).exists()) {
            throw DatabaseKeyUnavailableException(
                "PhoenixOS found an existing encrypted archive but its wrapped key record is missing. It will not generate a new key or overwrite the archive. Keep app data intact and use a verified backup/recovery process."
            )
        }

        val raw = ByteArray(PASSPHRASE_BYTES).also { java.security.SecureRandom().nextBytes(it) }
        try {
            val combined = encrypt(raw, getOrCreateAesKey())
            try {
                check(prefs.edit().putString(VALUE, Base64.encodeToString(combined, Base64.NO_WRAP)).commit()) {
                    "Could not persist the encrypted database key."
                }
            } finally {
                combined.fill(0)
            }
            return raw
        } catch (error: Throwable) {
            raw.fill(0)
            throw error
        }
    }

    @Synchronized
    fun stageRestoredPassphrase(context: Context, passphrase: ByteArray) {
        require(passphrase.size == PASSPHRASE_BYTES) { "Unexpected SQLCipher passphrase length." }
        val prefs = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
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

    @Synchronized
    fun commitStagedRestoredPassphrase(context: Context) {
        val prefs = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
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

    @Synchronized
    fun discardStagedRestoredPassphrase(context: Context) {
        check(
            context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
                .edit()
                .remove(PENDING_RESTORE_VALUE)
                .commit()
        ) { "Could not discard the staged restore key." }
    }

    @Synchronized
    fun hasStagedRestoredPassphrase(context: Context): Boolean =
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE).contains(PENDING_RESTORE_VALUE)

    /**
     * Deletes the wrapped database key and Keystore wrapping alias only after the
     * database and all SQLite sidecars have been removed by the wipe coordinator.
     */
    @Synchronized
    fun deleteAfterDatabaseRemoval(context: Context) {
        val databaseFile = context.getDatabasePath(databaseName)
        val databaseFiles = listOf(
            databaseFile,
            java.io.File(databaseFile.path + "-wal"),
            java.io.File(databaseFile.path + "-shm"),
            java.io.File(databaseFile.path + "-journal")
        )
        check(databaseFiles.none(java.io.File::exists)) {
            "The encrypted database or a SQLite sidecar still exists; the database key was retained."
        }

        val preferencesCleared = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keyStore.containsAlias(wrappingKeyAlias)) keyStore.deleteEntry(wrappingKeyAlias)
        check(preferencesCleared) { "The encrypted database was removed, but PhoenixOS could not clear its wrapped-key preferences." }
    }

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
        return keyStore.getKey(wrappingKeyAlias, null) as? SecretKey
    }

    private fun getOrCreateAesKey(): SecretKey {
        getExistingAesKey()?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                wrappingKeyAlias,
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
