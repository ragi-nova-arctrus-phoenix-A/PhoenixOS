package app.socialos.security

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-encrypted, portable envelope for an already-checkpointed SQLCipher database
 * snapshot and its 32-byte SQLCipher passphrase. This class does not close Room, checkpoint
 * WAL, install a restored key, or replace the live database; those orchestration steps must
 * be performed by the caller under an explicit maintenance/restore flow.
 */
object EncryptedBackupEnvelope {
    private val MAGIC = byteArrayOf(0x50, 0x48, 0x58, 0x42, 0x4B, 0x50, 0x31, 0x00) // PHXBKP1\0
    private const val VERSION = 1
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val KEY_BYTES = 32
    private const val ITERATIONS = 310_000
    private const val MAX_DATABASE_BYTES = 1024L * 1024L * 1024L
    private const val BUFFER_BYTES = 64 * 1024

    data class DecryptedBackup internal constructor(
        val databaseFile: File,
        val databasePassphrase: ByteArray
    ) {
        fun destroy() {
            databasePassphrase.fill(0)
            databaseFile.delete()
        }
    }

    fun encrypt(
        databaseSnapshot: File,
        destination: File,
        password: CharArray,
        databasePassphrase: ByteArray
    ) {
        validatePassword(password)
        require(databaseSnapshot.isFile) { "Database snapshot does not exist." }
        require(databaseSnapshot.length() in 1..MAX_DATABASE_BYTES) { "Database snapshot is empty or exceeds the backup size limit." }
        require(databasePassphrase.size == KEY_BYTES) { "Unexpected SQLCipher passphrase length." }
        require(!destination.exists()) { "Backup destination already exists; refusing to overwrite it." }
        val parent = destination.absoluteFile.parentFile ?: error("Backup destination has no parent directory.")
        require(parent.isDirectory || parent.mkdirs()) { "Could not create backup destination directory." }
        val temporary = File.createTempFile("phoenix-backup-", ".tmp", parent)
        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(SecureRandom()::nextBytes)
        try {
            val key = deriveKey(password, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce))
            }
            val raw = FileOutputStream(temporary)
            try {
                DataOutputStream(raw).apply {
                    write(MAGIC)
                    writeInt(VERSION)
                    write(salt)
                    write(nonce)
                    flush()
                }
                // CipherOutputStream writes the GCM tag and closes raw. The finally block
                // also closes raw if writing the header fails before the cipher stream exists.
                CipherOutputStream(raw, cipher).use { encrypted ->
                    encrypted.write(databasePassphrase)
                    FileInputStream(databaseSnapshot).use { input ->
                        val buffer = ByteArray(BUFFER_BYTES)
                        var copied = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            copied += count
                            require(copied <= MAX_DATABASE_BYTES) { "Database snapshot exceeded the backup size limit while reading." }
                            encrypted.write(buffer, 0, count)
                        }
                    }
                }
            } finally {
                runCatching { raw.close() }
            }
            check(temporary.renameTo(destination)) { "Could not atomically publish the encrypted backup." }
        } catch (error: Throwable) {
            temporary.delete()
            throw error
        } finally {
            salt.fill(0)
            nonce.fill(0)
        }
    }

    /** Decrypts into private staging, authenticates the entire payload, then exposes the DB file. */
    fun decrypt(
        backup: File,
        stagingDirectory: File,
        password: CharArray
    ): DecryptedBackup {
        validatePassword(password)
        require(backup.isFile) { "Backup file does not exist." }
        require(backup.length() <= MAX_DATABASE_BYTES + 1024L) { "Backup file exceeds the supported size limit." }
        require(stagingDirectory.isDirectory || stagingDirectory.mkdirs()) { "Could not create private restore staging directory." }
        val payload = File.createTempFile("phoenix-restore-payload-", ".tmp", stagingDirectory)
        var databaseFile: File? = null
        var decryptedPassphrase: ByteArray? = null
        try {
            FileInputStream(backup).use { raw ->
                val header = DataInputStream(raw)
                val magic = ByteArray(MAGIC.size)
                header.readFully(magic)
                require(magic.contentEquals(MAGIC)) { "This is not a supported PhoenixOS backup." }
                require(header.readInt() == VERSION) { "This PhoenixOS backup version is not supported." }
                val salt = ByteArray(SALT_BYTES)
                val nonce = ByteArray(NONCE_BYTES)
                header.readFully(salt)
                header.readFully(nonce)
                val key = deriveKey(password, salt)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, nonce))
                }
                try {
                    CipherInputStream(raw, cipher).use { decrypted ->
                        FileOutputStream(payload).use { output ->
                            val buffer = ByteArray(BUFFER_BYTES)
                            var copied = 0L
                            while (true) {
                                val count = decrypted.read(buffer)
                                if (count < 0) break
                                copied += count
                                require(copied <= MAX_DATABASE_BYTES + KEY_BYTES) { "Decrypted backup exceeds the supported size limit." }
                                output.write(buffer, 0, count)
                            }
                            output.fd.sync()
                        }
                    }
                } catch (error: IOException) {
                    if (hasCause<AEADBadTagException>(error)) throw SecurityException("Backup password is incorrect or the backup was modified.", error)
                    throw error
                } finally {
                    salt.fill(0)
                    nonce.fill(0)
                }
            }
            require(payload.length() > KEY_BYTES) { "Backup payload is incomplete." }
            val passphrase = ByteArray(KEY_BYTES)
            decryptedPassphrase = passphrase
            FileInputStream(payload).use { input ->
                var offset = 0
                while (offset < passphrase.size) {
                    val count = input.read(passphrase, offset, passphrase.size - offset)
                    if (count < 0) throw IOException("Backup SQLCipher key is incomplete.")
                    offset += count
                }
                val restoredDatabaseFile = File.createTempFile("phoenix-restored-db-", ".sqlite", stagingDirectory)
                databaseFile = restoredDatabaseFile
                FileOutputStream(restoredDatabaseFile).use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                    }
                    output.fd.sync()
                }
            }
            val restoredDatabaseFile = requireNotNull(databaseFile)
            require(restoredDatabaseFile.length() > 0L) { "Backup database snapshot is empty." }
            decryptedPassphrase = null
            return DecryptedBackup(restoredDatabaseFile, passphrase)
        } catch (error: Throwable) {
            decryptedPassphrase?.fill(0)
            databaseFile?.delete()
            throw error
        } finally {
            payload.delete()
        }
    }

    private fun validatePassword(password: CharArray) {
        require(password.size in 12..256) { "Choose a backup password between 12 and 256 characters." }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        return try {
            val encoded = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            try {
                SecretKeySpec(encoded, "AES")
            } finally {
                encoded.fill(0)
            }
        } finally {
            spec.clearPassword()
        }
    }

    private inline fun <reified T : Throwable> hasCause(error: Throwable): Boolean {
        val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
        var current: Throwable? = error
        while (current != null && seen.add(current)) {
            if (current is T) return true
            current = current.cause
        }
        return false
    }
}
