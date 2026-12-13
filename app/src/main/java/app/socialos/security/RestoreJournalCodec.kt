package app.socialos.security

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Strict, deterministic binary representation for [RestoreJournal].
 *
 * The journal stores only transaction metadata and SHA-256 fingerprints. It never stores
 * database passphrases, passwords, SQLCipher keys, or decrypted key material.
 */
internal object RestoreJournalCodec {
    private const val MAGIC = 0x5048524A // "PHRJ"
    private const val VERSION = RestoreJournal.CURRENT_FORMAT_VERSION
    private const val DIGEST_BYTES = 32
    private const val MAX_ENCODED_BYTES = 4 * 1024
    private const val MAX_TRANSACTION_ID_BYTES = 128
    private const val MAX_PHASE_BYTES = 64
    private const val SHA256_HEX_BYTES = 64

    fun encode(journal: RestoreJournal): ByteArray {
        require(journal.formatVersion == VERSION) { "Unsupported restore journal version." }
        val payloadBytes = ByteArrayOutputStream().use { payloadBuffer ->
            DataOutputStream(payloadBuffer).use { output ->
                writeString(output, journal.transactionId, MAX_TRANSACTION_ID_BYTES)
                writeString(output, journal.phase.name, MAX_PHASE_BYTES)
                writeString(output, journal.previousDatabaseSha256, SHA256_HEX_BYTES)
                writeString(output, journal.candidateDatabaseSha256, SHA256_HEX_BYTES)
                writeString(output, journal.previousWrappedKeySha256, SHA256_HEX_BYTES)
                writeString(output, journal.candidateWrappedKeySha256, SHA256_HEX_BYTES)
                output.writeLong(journal.createdAtEpochMillis)
                output.writeLong(journal.updatedAtEpochMillis)
            }
            payloadBuffer.toByteArray()
        }

        val body = ByteArrayOutputStream().use { bodyBuffer ->
            DataOutputStream(bodyBuffer).use { output ->
                output.writeInt(MAGIC)
                output.writeInt(VERSION)
                output.writeInt(payloadBytes.size)
                output.write(payloadBytes)
            }
            bodyBuffer.toByteArray()
        }
        require(body.size + DIGEST_BYTES <= MAX_ENCODED_BYTES) {
            "Restore journal exceeds the maximum supported size."
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(body)
        return body + digest
    }

    fun decode(encoded: ByteArray): RestoreJournal {
        require(encoded.size in (12 + DIGEST_BYTES)..MAX_ENCODED_BYTES) {
            "Restore journal has an invalid encoded length."
        }
        val bodyLength = encoded.size - DIGEST_BYTES
        val body = encoded.copyOfRange(0, bodyLength)
        val suppliedDigest = encoded.copyOfRange(bodyLength, encoded.size)
        val expectedDigest = MessageDigest.getInstance("SHA-256").digest(body)
        require(MessageDigest.isEqual(expectedDigest, suppliedDigest)) {
            "Restore journal checksum verification failed."
        }

        return DataInputStream(ByteArrayInputStream(body)).use { input ->
            require(input.readInt() == MAGIC) { "Restore journal magic value is invalid." }
            val version = input.readInt()
            require(version == VERSION) { "Unsupported restore journal version: $version." }
            val payloadLength = input.readInt()
            require(payloadLength >= 0 && payloadLength == input.available()) {
                "Restore journal payload length is invalid."
            }

            val transactionId = readString(input, MAX_TRANSACTION_ID_BYTES)
            val phaseName = readString(input, MAX_PHASE_BYTES)
            val phase = try {
                RestorePhase.valueOf(phaseName)
            } catch (error: IllegalArgumentException) {
                throw IllegalArgumentException("Restore journal phase is unknown.", error)
            }
            val previousDatabaseSha256 = readString(input, SHA256_HEX_BYTES)
            val candidateDatabaseSha256 = readString(input, SHA256_HEX_BYTES)
            val previousWrappedKeySha256 = readString(input, SHA256_HEX_BYTES)
            val candidateWrappedKeySha256 = readString(input, SHA256_HEX_BYTES)
            val createdAtEpochMillis = input.readLong()
            val updatedAtEpochMillis = input.readLong()
            require(input.available() == 0) { "Restore journal contains unexpected trailing data." }

            RestoreJournal(
                transactionId = transactionId,
                phase = phase,
                previousDatabaseSha256 = previousDatabaseSha256,
                candidateDatabaseSha256 = candidateDatabaseSha256,
                previousWrappedKeySha256 = previousWrappedKeySha256,
                candidateWrappedKeySha256 = candidateWrappedKeySha256,
                createdAtEpochMillis = createdAtEpochMillis,
                updatedAtEpochMillis = updatedAtEpochMillis,
                formatVersion = version
            )
        }
    }

    private fun writeString(output: DataOutputStream, value: String, maximumBytes: Int) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        require(bytes.isNotEmpty() && bytes.size <= maximumBytes) {
            "Restore journal string length is invalid."
        }
        output.writeInt(bytes.size)
        output.write(bytes)
    }

    private fun readString(input: DataInputStream, maximumBytes: Int): String {
        val length = input.readInt()
        require(length in 1..maximumBytes && length <= input.available()) {
            "Restore journal string length is invalid."
        }
        val bytes = ByteArray(length)
        input.readFully(bytes)
        return StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    }
}
