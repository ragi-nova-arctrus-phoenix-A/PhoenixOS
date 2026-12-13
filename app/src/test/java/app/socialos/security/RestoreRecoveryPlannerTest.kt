package app.socialos.security

import org.junit.Assert.assertEquals
import org.junit.Test

class RestoreRecoveryPlannerTest {
    private val journal = RestoreJournal(
        transactionId = "planner-test",
        phase = RestorePhase.PREPARED,
        previousDatabaseSha256 = OLD_DB,
        candidateDatabaseSha256 = NEW_DB,
        previousWrappedKeySha256 = OLD_KEY,
        candidateWrappedKeySha256 = NEW_KEY,
        createdAtEpochMillis = 1L,
        updatedAtEpochMillis = 1L
    )

    @Test
    fun noJournalIsSafeOnlyWhenEveryTransactionArtifactIsAbsent() {
        assertEquals(
            RestoreRecoveryAction.NO_TRANSACTION,
            RestoreRecoveryPlanner.plan(null, snapshot())
        )
        assertEquals(
            RestoreRecoveryAction.NO_TRANSACTION,
            RestoreRecoveryPlanner.plan(null, snapshot(liveDb = OLD_DB, activeKey = OLD_KEY))
        )
        assertEquals(
            RestoreRecoveryAction.REFUSE,
            RestoreRecoveryPlanner.plan(null, snapshot(candidateDb = NEW_DB))
        )
    }

    @Test
    fun incompleteFilesystemObservationAlwaysRefusesRecovery() {
        assertEquals(
            RestoreRecoveryAction.REFUSE,
            RestoreRecoveryPlanner.plan(
                journal,
                snapshot(liveDb = OLD_DB, activeKey = OLD_KEY, complete = false)
            )
        )
    }

    @Test
    fun detectsCrashBeforeAndAfterOldDatabaseRename() {
        assertEquals(
            RestoreRecoveryAction.PRESERVE_OLD_DATABASE,
            plan(RestorePhase.INSTALLING, snapshot(
                liveDb = OLD_DB, candidateDb = NEW_DB,
                activeKey = OLD_KEY, candidateKey = NEW_KEY
            ))
        )
        assertEquals(
            RestoreRecoveryAction.INSTALL_CANDIDATE_DATABASE,
            plan(RestorePhase.INSTALLING, snapshot(
                rollbackDb = OLD_DB, candidateDb = NEW_DB,
                activeKey = OLD_KEY, candidateKey = NEW_KEY
            ))
        )
    }

    @Test
    fun detectsCrashAfterCandidateDatabaseRenameButBeforeKeyPromotion() {
        assertEquals(
            RestoreRecoveryAction.COMMIT_CANDIDATE_KEY,
            plan(RestorePhase.CANDIDATE_DATABASE_INSTALLED, snapshot(
                liveDb = NEW_DB, rollbackDb = OLD_DB,
                activeKey = OLD_KEY, candidateKey = NEW_KEY
            ))
        )
    }

    @Test
    fun detectsCrashAfterKeyPromotionButBeforeJournalCheckpoint() {
        assertEquals(
            RestoreRecoveryAction.VERIFY_CANDIDATE_PAIR,
            plan(RestorePhase.CANDIDATE_DATABASE_INSTALLED, snapshot(
                liveDb = NEW_DB, rollbackDb = OLD_DB,
                activeKey = NEW_KEY, rollbackKey = OLD_KEY
            ))
        )
    }

    @Test
    fun cleanupCanResumeAfterEitherRollbackArtifactWasAlreadyRemoved() {
        assertEquals(
            RestoreRecoveryAction.CLEANUP_ROLLBACK_MATERIAL,
            plan(RestorePhase.CLEANUP_PENDING, snapshot(
                liveDb = NEW_DB, rollbackDb = OLD_DB,
                activeKey = NEW_KEY, rollbackKey = OLD_KEY
            ))
        )
        assertEquals(
            RestoreRecoveryAction.CLEANUP_ROLLBACK_MATERIAL,
            plan(RestorePhase.CLEANUP_PENDING, snapshot(
                liveDb = NEW_DB, activeKey = NEW_KEY, rollbackKey = OLD_KEY
            ))
        )
        assertEquals(
            RestoreRecoveryAction.CLEANUP_ROLLBACK_MATERIAL,
            plan(RestorePhase.CLEANUP_PENDING, snapshot(
                liveDb = NEW_DB, rollbackDb = OLD_DB, activeKey = NEW_KEY
            ))
        )
    }

    @Test
    fun rejectsUnexpectedFingerprintInsteadOfGuessing() {
        assertEquals(
            RestoreRecoveryAction.REFUSE,
            plan(RestorePhase.CANDIDATE_DATABASE_INSTALLED, snapshot(
                liveDb = "f".repeat(64), rollbackDb = OLD_DB,
                activeKey = OLD_KEY, candidateKey = NEW_KEY
            ))
        )
    }

    @Test
    fun rollbackPlannerSeparatesDatabaseAndKeyRestoration() {
        assertEquals(
            RestoreRecoveryAction.RESTORE_OLD_DATABASE,
            plan(RestorePhase.ROLLBACK_REQUIRED, snapshot(
                liveDb = NEW_DB, rollbackDb = OLD_DB,
                activeKey = NEW_KEY, rollbackKey = OLD_KEY
            ))
        )
        assertEquals(
            RestoreRecoveryAction.RESTORE_OLD_KEY,
            plan(RestorePhase.OLD_DATABASE_RESTORED, snapshot(
                liveDb = OLD_DB, activeKey = NEW_KEY, rollbackKey = OLD_KEY,
                candidateDb = NEW_DB
            ))
        )
        assertEquals(
            RestoreRecoveryAction.DISCARD_STAGED_AND_FINISH_ROLLBACK,
            plan(RestorePhase.OLD_KEY_RESTORED, snapshot(
                liveDb = OLD_DB, activeKey = OLD_KEY, candidateDb = NEW_DB
            ))
        )
    }

    private fun plan(phase: RestorePhase, observed: RestoreArtifactSnapshot) =
        RestoreRecoveryPlanner.plan(journal.copy(phase = phase), observed)

    private fun snapshot(
        liveDb: String? = null,
        candidateDb: String? = null,
        rollbackDb: String? = null,
        activeKey: String? = null,
        candidateKey: String? = null,
        rollbackKey: String? = null,
        complete: Boolean = true
    ) = RestoreArtifactSnapshot(
        liveDatabaseSha256 = liveDb,
        candidateDatabaseSha256 = candidateDb,
        rollbackDatabaseSha256 = rollbackDb,
        activeWrappedKeySha256 = activeKey,
        candidateWrappedKeySha256 = candidateKey,
        rollbackWrappedKeySha256 = rollbackKey,
        observationComplete = complete
    )

    private companion object {
        const val OLD_DB = "a".repeat(64)
        const val NEW_DB = "b".repeat(64)
        const val OLD_KEY = "c".repeat(64)
        const val NEW_KEY = "d".repeat(64)
    }
}
