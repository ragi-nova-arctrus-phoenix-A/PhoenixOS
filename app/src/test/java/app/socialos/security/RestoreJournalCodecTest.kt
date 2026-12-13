package app.socialos.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

class RestoreJournalCodecTest {
    private val journal = RestoreJournal(
        transactionId = "restore-codec-test",
        phase = RestorePhase.CANDIDATE_DATABASE_INSTALLED,
        previousDatabaseSha256 = "a".repeat(64),
        candidateDatabaseSha256 = "b".repeat(64),
        previousWrappedKeySha256 = "c".repeat(64),
        candidateWrappedKeySha256 = "d".repeat(64),
        createdAtEpochMillis = 1_700_000_000_000L,
        updatedAtEpochMillis = 1_700_000_000_123L
    )

    @Test
    fun roundTripsEveryJournalField() {
        val decoded = RestoreJournalCodec.decode(RestoreJournalCodec.encode(journal))

        assertEquals(journal, decoded)
    }

    @Test
    fun encodingIsDeterministic() {
        assertArrayEquals(
            RestoreJournalCodec.encode(journal),
            RestoreJournalCodec.encode(journal)
        )
    }

    @Test
    fun rejectsTruncatedAndOversizedRecords() {
        val encoded = RestoreJournalCodec.encode(journal)

        assertInvalid(encoded.copyOf(encoded.size - 1))
        assertInvalid(encoded + ByteArray(4 * 1024))
    }

    @Test
    fun rejectsChecksumTampering() {
        val encoded = RestoreJournalCodec.encode(journal)
        encoded[encoded.lastIndex - 1] = (encoded[encoded.lastIndex - 1].toInt() xor 0x01).toByte()

        assertInvalid(encoded)
    }

    @Test
    fun rejectsUnknownFormatVersionEvenWithValidChecksum() {
        val encoded = RestoreJournalCodec.encode(journal)
        val bodyLength = encoded.size - 32
        val body = encoded.copyOfRange(0, bodyLength)
        ByteBuffer.wrap(body).order(ByteOrder.BIG_ENDIAN).putInt(4, 99)
        val digest = MessageDigest.getInstance("SHA-256").digest(body)
        val unknownVersion = body + digest

        assertInvalid(unknownVersion)
    }

    @Test
    fun encodedJournalDoesNotContainPlaintextKeyMaterial() {
        val encoded = RestoreJournalCodec.encode(journal)
        val printable = encoded.toString(Charsets.ISO_8859_1)

        assertFalse(printable.contains("plaintext-passphrase"))
        assertTrue(encoded.size <= 4 * 1024)
    }

    private fun assertInvalid(bytes: ByteArray) {
        val error = runCatching { RestoreJournalCodec.decode(bytes) }.exceptionOrNull()
        assertTrue("Expected invalid journal to be rejected.", error is IllegalArgumentException)
    }
}
