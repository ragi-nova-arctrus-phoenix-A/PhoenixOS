package app.socialos.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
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
    fun stageRestoredPassphrase(context: Context, passphrase: ByteArray, transactionId: String) =
        backend.stageRestoredPassphrase(context, passphrase, transactionId)
    fun commitStagedRestoredPassphrase(context: Context) = backend.commitStagedRestoredPassphrase(context)
    fun commitStagedRestoredPassphrase(context: Context, transactionId: String) =
        backend.commitStagedRestoredPassphrase(context, transactionId)
    fun commitStagedRestoredPassphrase(
        context: Context,
        transactionId: String,
        expectedCandidateFingerprint: String
    ) = backend.commitStagedRestoredPassphrase(context, transactionId, expectedCandidateFingerprint)
    fun restorePreviousPassphrase(
        context: Context,
        transactionId: String,
        expectedPreviousFingerprint: String,
        expectedCurrentFingerprint: String
    ) = backend.restorePreviousPassphrase(
        context, transactionId, expectedPreviousFingerprint, expectedCurrentFingerprint
    )
    fun discardRestoreRollbackMaterial(context: Context, transactionId: String, expectedActiveFingerprint: String) =
        backend.discardRestoreRollbackMaterial(context, transactionId, expectedActiveFingerprint)
    fun getRestoreTransactionId(context: Context): String? = backend.getRestoreTransactionId(context)
    fun hasRestoreRollbackMaterial(context: Context, transactionId: String): Boolean =
        backend.hasRestoreRollbackMaterial(context, transactionId)
    fun getActiveWrappedKeyFingerprint(context: Context): String? =
        backend.getActiveWrappedKeyFingerprint(context)
    fun getStagedWrappedKeyFingerprint(context: Context): String? =
        backend.getStagedWrappedKeyFingerprint(context)
    fun getRollbackWrappedKeyFingerprint(context: Context): String? =
        backend.getRollbackWrappedKeyFingerprint(context)
    fun discardStagedRestoredPassphrase(context: Context) = backend.discardStagedRestoredPassphrase(context)
    fun discardStagedRestoredPassphrase(context: Context, transactionId: String) =
        backend.discardStagedRestoredPassphrase(context, transactionId)
    fun hasStagedRestoredPassphrase(context: Context): Boolean = backend.hasStagedRestoredPassphrase(context)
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
        const val ROLLBACK_RESTORE_VALUE = "restore_rollback_wrapped_db_key"
        const val ROLLBACK_TRANSACTION_ID = "restore_rollback_transaction_id"
        const val PASSPHRASE_BYTES = 32
        const val GCM_NONCE_BYTES = 12
        val TRANSACTION_ID = Regex("^[A-Za-z0-9._-]{1,128}$")
        val SHA256_HEX = Regex("^[0-9a-f]{64}$")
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
        stageRestoredPassphrase(context, passphrase, UUID.randomUUID().toString())
    }

    /**
     * Stages the candidate and preserves the previous wrapped key in the same synchronous
     * preferences commit. The transaction ID binds later promotion, rollback and cleanup calls.
     */
    @Synchronized
    fun stageRestoredPassphrase(context: Context, passphrase: ByteArray, transactionId: String) {
        require(passphrase.size == PASSPHRASE_BYTES) { "Unexpected SQLCipher passphrase length." }
        require(TRANSACTION_ID.matches(transactionId)) { "Invalid restore transaction ID." }
        val prefs = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        check(!prefs.contains(PENDING_RESTORE_VALUE) &&
            !prefs.contains(ROLLBACK_RESTORE_VALUE) &&
            !prefs.contains(ROLLBACK_TRANSACTION_ID)
        ) { "A restore transaction is already staged or awaiting cleanup." }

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
                    .putString(ROLLBACK_RESTORE_VALUE, active)
                    .putString(ROLLBACK_TRANSACTION_ID, transactionId)
                    .commit()
            ) { "Could not persist the staged restore key and rollback protection." }
        } finally {
            staged.fill(0)
        }
    }

    @Synchronized
    fun commitStagedRestoredPassphrase(context: Context) {
        val transactionId = getRestoreTransactionId(context)
            ?: throw IllegalStateException("Restore rollback protection is missing.")
        commitStagedRestoredPassphrase(context, transactionId)
    }

    @Synchronized
    fun commitStagedRestoredPassphrase(context: Context, transactionId: String) {
        val expectedCandidate = getStagedWrappedKeyFingerprint(context)
            ?: getActiveWrappedKeyFingerprint(context)
            ?: throw IllegalStateException("The candidate wrapped-key fingerprint is unavailable.")
        commitStagedRestoredPassphrase(context, transactionId, expectedCandidate)
    }

    @Synchronized
    fun commitStagedRestoredPassphrase(
        context: Context,
        transactionId: String,
        expectedCandidateFingerprint: String
    ) {
        require(TRANSACTION_ID.matches(transactionId)) { "Invalid restore transaction ID." }
        require(SHA256_HEX.matches(expectedCandidateFingerprint)) { "Invalid candidate-key fingerprint." }
        val prefs = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        check(prefs.getString(ROLLBACK_TRANSACTION_ID, null) == transactionId) {
            "Restore transaction ID does not match the preserved rollback key."
        }
        val rollback = prefs.getString(ROLLBACK_RESTORE_VALUE, null)
            ?: throw IllegalStateException("The previous wrapped key is not preserved.")
        val active = prefs.getString(VALUE, null)
            ?: throw DatabaseKeyUnavailableException("The active wrapped database key is missing.")
        val staged = prefs.getString(PENDING_RESTORE_VALUE, null)
        val key = getExistingAesKey()
            ?: throw DatabaseKeyUnavailableException("The existing Android Keystore wrapping key is unavailable.")
        val previousPassphrase = try {
            decryptBase64(rollback, key)
        } catch (error: Exception) {
            throw DatabaseKeyUnavailableException("The preserved previous database key could not be authenticated.", error)
        }
        try {
            require(previousPassphrase.size == PASSPHRASE_BYTES) {
                "The preserved previous database key has an unexpected length."
            }
        } finally {
            previousPassphrase.fill(0)
        }

        if (staged == null) {
            // A prior commit may have reached disk before the journal checkpoint. Require the
            // journal's expected candidate fingerprint before treating the retry as successful.
            check(active != rollback &&
                wrappedFingerprint(active) == expectedCandidateFingerprint
            ) { "The active key does not match the committed restore candidate." }
            val activePassphrase = try {
                decryptBase64(active, key)
            } catch (error: Exception) {
                throw DatabaseKeyUnavailableException("The active restore key could not be authenticated.", error)
            }
            try {
                require(activePassphrase.size == PASSPHRASE_BYTES) {
                    "The active restore key has an unexpected length."
                }
            } finally {
                activePassphrase.fill(0)
            }
            return
        }

        check(wrappedFingerprint(staged) == expectedCandidateFingerprint) {
            "The staged wrapped key does not match the journal candidate fingerprint."
        }
        check(active == rollback) {
            "The active wrapped key changed after restore staging; refusing promotion."
        }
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

    /**
     * Restores the old wrapped blob. A missing rollback slot is accepted only when the active
     * blob already has the expected old fingerprint, making recovery idempotent after commit.
     */
    @Synchronized
    fun restorePreviousPassphrase(
        context: Context,
        transactionId: String,
        expectedPreviousFingerprint: String,
        expectedCurrentFingerprint: String
    ) {
        require(TRANSACTION_ID.matches(transactionId)) { "Invalid restore transaction ID." }
        require(SHA256_HEX.matches(expectedPreviousFingerprint)) { "Invalid previous-key fingerprint." }
        require(SHA256_HEX.matches(expectedCurrentFingerprint)) { "Invalid current-key fingerprint." }
        val prefs = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        val rollback = prefs.getString(ROLLBACK_RESTORE_VALUE, null)
        if (rollback == null) {
            check(!prefs.contains(ROLLBACK_TRANSACTION_ID) &&
                !prefs.contains(PENDING_RESTORE_VALUE)
            ) { "Restore rollback metadata is inconsistent." }
            val active = prefs.getString(VALUE, null)
            check(active != null && wrappedFingerprint(active) == expectedPreviousFingerprint) {
                "The previous wrapped key is unavailable for this restore transaction."
            }
            return
        }
        check(prefs.getString(ROLLBACK_TRANSACTION_ID, null) == transactionId) {
            "Restore transaction ID does not match the preserved rollback key."
        }
        check(wrappedFingerprint(rollback) == expectedPreviousFingerprint) {
            "The preserved previous wrapped key does not match the journal fingerprint."
        }
        val activeBeforeRestore = prefs.getString(VALUE, null)
            ?: throw DatabaseKeyUnavailableException("The active wrapped database key is missing.")
        check(
            wrappedFingerprint(activeBeforeRestore) == expectedPreviousFingerprint ||
                wrappedFingerprint(activeBeforeRestore) == expectedCurrentFingerprint
        ) { "The active wrapped key does not match either side of this restore transaction." }
        val key = getExistingAesKey()
            ?: throw DatabaseKeyUnavailableException("The existing Android Keystore wrapping key is unavailable.")
        val previous = try {
            decryptBase64(rollback, key)
        } catch (error: Exception) {
            throw DatabaseKeyUnavailableException("The preserved previous database key could not be authenticated.", error)
        }
        try {
            require(previous.size == PASSPHRASE_BYTES) { "The previous database key has an unexpected length." }
            val active = prefs.getString(VALUE, null)
            if (active != null) {
                val activePassphrase = try {
                    decryptBase64(active, key)
                } catch (error: Exception) {
                    throw DatabaseKeyUnavailableException("The current active database key could not be authenticated.", error)
                }
                try {
                    require(activePassphrase.size == PASSPHRASE_BYTES) {
                        "The current active database key has an unexpected length."
                    }
                } finally {
                    activePassphrase.fill(0)
                }
            }
            check(
                prefs.edit()
                    .putString(VALUE, rollback)
                    .remove(PENDING_RESTORE_VALUE)
                    .remove(ROLLBACK_RESTORE_VALUE)
                    .remove(ROLLBACK_TRANSACTION_ID)
                    .commit()
            ) { "Could not restore the previous wrapped database key." }
        } finally {
            previous.fill(0)
        }
    }

    /**
     * Retires rollback custody only after the coordinator has verified the installed database
     * and supplies the expected active wrapped-key fingerprint.
     */
    @Synchronized
    fun discardRestoreRollbackMaterial(
        context: Context,
        transactionId: String,
        expectedActiveFingerprint: String
    ) {
        require(TRANSACTION_ID.matches(transactionId)) { "Invalid restore transaction ID." }
        require(SHA256_HEX.matches(expectedActiveFingerprint)) { "Invalid active-key fingerprint." }
        val prefs = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        val active = prefs.getString(VALUE, null)
            ?: throw DatabaseKeyUnavailableException("The active wrapped database key is missing.")
        check(wrappedFingerprint(active) == expectedActiveFingerprint) {
            "The active wrapped key does not match the verified restore transaction."
        }
        val rollback = prefs.getString(ROLLBACK_RESTORE_VALUE, null)
        if (rollback == null) {
            check(prefs.getString(ROLLBACK_TRANSACTION_ID, null) == null &&
                !prefs.contains(PENDING_RESTORE_VALUE)
            ) { "Restore rollback metadata is inconsistent." }
            return
        }
        check(prefs.getString(ROLLBACK_TRANSACTION_ID, null) == transactionId) {
            "Restore transaction ID does not match the preserved rollback key."
        }
        check(!prefs.contains(PENDING_RESTORE_VALUE)) {
            "Cannot retire rollback protection while a candidate key is still pending."
        }
        val key = getExistingAesKey()
            ?: throw DatabaseKeyUnavailableException("The existing Android Keystore wrapping key is unavailable.")
        val rollbackPassphrase = try {
            decryptBase64(rollback, key)
        } catch (error: Exception) {
            throw DatabaseKeyUnavailableException("The preserved previous database key could not be authenticated.", error)
        }
        try {
            require(rollbackPassphrase.size == PASSPHRASE_BYTES) {
                "The preserved previous database key has an unexpected length."
            }
        } finally {
            rollbackPassphrase.fill(0)
        }
        val activePassphrase = try {
            decryptBase64(active, key)
        } catch (error: Exception) {
            throw DatabaseKeyUnavailableException("The active restore key could not be authenticated.", error)
        }
        try {
            require(activePassphrase.size == PASSPHRASE_BYTES) {
                "The active restore key has an unexpected length."
            }
            check(
                prefs.edit()
                    .remove(ROLLBACK_RESTORE_VALUE)
                    .remove(ROLLBACK_TRANSACTION_ID)
                    .commit()
            ) { "Could not retire restore rollback protection." }
        } finally {
            activePassphrase.fill(0)
        }
    }

    @Synchronized
    fun discardStagedRestoredPassphrase(context: Context) {
        val transactionId = getRestoreTransactionId(context) ?: run {
            val prefs = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
            if (!prefs.contains(PENDING_RESTORE_VALUE) &&
                !prefs.contains(ROLLBACK_RESTORE_VALUE)
            ) return
            throw IllegalStateException("Restore transaction metadata is missing.")
        }
        discardStagedRestoredPassphrase(context, transactionId)
    }

    @Synchronized
    fun discardStagedRestoredPassphrase(context: Context, transactionId: String) {
        require(TRANSACTION_ID.matches(transactionId)) { "Invalid restore transaction ID." }
        val prefs = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        if (!prefs.contains(PENDING_RESTORE_VALUE) &&
            !prefs.contains(ROLLBACK_RESTORE_VALUE) &&
            !prefs.contains(ROLLBACK_TRANSACTION_ID)
        ) return
        check(prefs.getString(ROLLBACK_TRANSACTION_ID, null) == transactionId) {
            "Restore transaction ID does not match the staged key."
        }
        val active = prefs.getString(VALUE, null)
        val rollback = prefs.getString(ROLLBACK_RESTORE_VALUE, null)
        check(active != null && rollback != null && active == rollback) {
            "Cannot discard staged restore data after key promotion; restore or explicitly retire rollback protection."
        }
        val key = getExistingAesKey()
            ?: throw DatabaseKeyUnavailableException("The existing Android Keystore wrapping key is unavailable.")
        val verified = try {
            decryptBase64(rollback, key)
        } catch (error: Exception) {
            throw DatabaseKeyUnavailableException("The preserved previous database key could not be authenticated.", error)
        }
        try {
            require(verified.size == PASSPHRASE_BYTES) {
                "The preserved previous database key has an unexpected length."
            }
            check(
                prefs.edit()
                    .remove(PENDING_RESTORE_VALUE)
                    .remove(ROLLBACK_RESTORE_VALUE)
                    .remove(ROLLBACK_TRANSACTION_ID)
                    .commit()
            ) { "Could not discard the staged restore key." }
        } finally {
            verified.fill(0)
        }
    }

    @Synchronized
    fun getRestoreTransactionId(context: Context): String? =
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
            .getString(ROLLBACK_TRANSACTION_ID, null)

    @Synchronized
    fun hasRestoreRollbackMaterial(context: Context, transactionId: String): Boolean {
        val prefs = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        return prefs.getString(ROLLBACK_TRANSACTION_ID, null) == transactionId &&
            prefs.contains(ROLLBACK_RESTORE_VALUE)
    }

    @Synchronized
    fun getActiveWrappedKeyFingerprint(context: Context): String? =
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
            .getString(VALUE, null)?.let(::wrappedFingerprint)

    @Synchronized
    fun getStagedWrappedKeyFingerprint(context: Context): String? =
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
            .getString(PENDING_RESTORE_VALUE, null)?.let(::wrappedFingerprint)

    @Synchronized
    fun getRollbackWrappedKeyFingerprint(context: Context): String? =
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
            .getString(ROLLBACK_RESTORE_VALUE, null)?.let(::wrappedFingerprint)

    @Synchronized
    fun hasStagedRestoredPassphrase(context: Context): Boolean =
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE).contains(PENDING_RESTORE_VALUE)

    private fun wrappedFingerprint(encoded: String): String {
        val wrapped = Base64.decode(encoded, Base64.NO_WRAP)
        return try {
            MessageDigest.getInstance("SHA-256").digest(wrapped)
                .joinToString("") { "%02x".format(it) }
        } finally {
            wrapped.fill(0)
        }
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
