package app.socialos.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RestoreJournalTest {
    private val journal = RestoreJournal(
        transactionId = "restore-test-001",
        phase = RestorePhase.PREPARED,
        previousDatabaseSha256 = "1".repeat(64),
        candidateDatabaseSha256 = "2".repeat(64),
        previousWrappedKeySha256 = "3".repeat(64),
        candidateWrappedKeySha256 = "4".repeat(64),
        createdAtEpochMillis = 100L,
        updatedAtEpochMillis = 100L
    )

    @Test
    fun acceptsEveryForwardInstallationTransition() {
        val phases = listOf(
            RestorePhase.VALIDATED,
            RestorePhase.INSTALLING,
            RestorePhase.OLD_DATABASE_PRESERVED,
            RestorePhase.CANDIDATE_DATABASE_INSTALLED,
            RestorePhase.CANDIDATE_KEY_COMMITTED,
            RestorePhase.VERIFIED,
            RestorePhase.CLEANUP_PENDING,
            RestorePhase.COMMITTED
        )
        val result = phases.fold(journal) { current, next ->
            current.transitionTo(next, current.updatedAtEpochMillis + 1L)
        }

        assertEquals(RestorePhase.COMMITTED, result.phase)
        assertEquals(108L, result.updatedAtEpochMillis)
        assertEquals(journal.transactionId, result.transactionId)
        assertEquals(journal.previousWrappedKeySha256, result.previousWrappedKeySha256)
        assertEquals(journal.candidateWrappedKeySha256, result.candidateWrappedKeySha256)
    }

    @Test
    fun rollbackRequiresDatabaseAndKeyRestorationToBeRecordedSeparately() {
        val phases = listOf(
            RestorePhase.VALIDATED,
            RestorePhase.INSTALLING,
            RestorePhase.OLD_DATABASE_PRESERVED,
            RestorePhase.ROLLBACK_REQUIRED,
            RestorePhase.OLD_DATABASE_RESTORED,
            RestorePhase.OLD_KEY_RESTORED,
            RestorePhase.ROLLED_BACK
        )
        val result = phases.fold(journal) { current, next ->
            current.transitionTo(next, current.updatedAtEpochMillis + 1L)
        }

        assertEquals(RestorePhase.ROLLED_BACK, result.phase)
        assertEquals(107L, result.updatedAtEpochMillis)
    }

    @Test
    fun refusesToSkipTheDatabasePreservationBoundary() {
        val error = runCatching {
            journal.transitionTo(RestorePhase.CANDIDATE_DATABASE_INSTALLED, 101L)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals(RestorePhase.PREPARED, journal.phase)
    }

    @Test
    fun refusesKeyPromotionBeforeCandidateDatabaseInstall() {
        val validated = journal.transitionTo(RestorePhase.VALIDATED, 101L)
        val installing = validated.transitionTo(RestorePhase.INSTALLING, 102L)
        val preserved = installing.transitionTo(RestorePhase.OLD_DATABASE_PRESERVED, 103L)

        val error = runCatching {
            preserved.transitionTo(RestorePhase.CANDIDATE_KEY_COMMITTED, 104L)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals(RestorePhase.OLD_DATABASE_PRESERVED, preserved.phase)
    }

    @Test
    fun refusesRollbackAfterVerifiedCommit() {
        val verified = listOf(
            RestorePhase.VALIDATED,
            RestorePhase.INSTALLING,
            RestorePhase.OLD_DATABASE_PRESERVED,
            RestorePhase.CANDIDATE_DATABASE_INSTALLED,
            RestorePhase.CANDIDATE_KEY_COMMITTED,
            RestorePhase.VERIFIED
        ).fold(journal) { current, next ->
            current.transitionTo(next, current.updatedAtEpochMillis + 1L)
        }

        val error = runCatching {
            verified.transitionTo(RestorePhase.ROLLBACK_REQUIRED, 107L)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals(RestorePhase.VERIFIED, verified.phase)
    }

    @Test
    fun cancellationIsOnlyAllowedBeforeInstallationStarts() {
        val cancelled = journal.transitionTo(RestorePhase.CANCELLED, 101L)
        assertEquals(RestorePhase.CANCELLED, cancelled.phase)

        val validated = journal.transitionTo(RestorePhase.VALIDATED, 101L)
        val installing = validated.transitionTo(RestorePhase.INSTALLING, 102L)
        val error = runCatching {
            installing.transitionTo(RestorePhase.CANCELLED, 103L)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun refusesNonMonotonicTimestampsAndMalformedFingerprints() {
        val timestampError = runCatching {
            journal.transitionTo(RestorePhase.VALIDATED, 99L)
        }.exceptionOrNull()
        val fingerprintError = runCatching {
            journal.copy(candidateDatabaseSha256 = "not-a-digest")
        }.exceptionOrNull()

        assertTrue(timestampError is IllegalArgumentException)
        assertTrue(fingerprintError is IllegalArgumentException)
        assertNotEquals(RestorePhase.VALIDATED, journal.phase)
    }

    @Test
    fun journalContainsFingerprintsRatherThanPlaintextKeyMaterial() {
        val serializedFields = listOf(
            journal.previousDatabaseSha256,
            journal.candidateDatabaseSha256,
            journal.previousWrappedKeySha256,
            journal.candidateWrappedKeySha256
        ).joinToString("|")

        assertEquals(4, serializedFields.split("|").size)
        assertTrue(!serializedFields.contains("plaintext-passphrase"))
    }
}
