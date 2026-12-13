package app.socialos.security

/**
 * Snapshot of the six transaction artifacts, represented by their SHA-256 fingerprints.
 * A null fingerprint means the coordinator positively observed that artifact as absent.
 * An unreadable/uninspectable artifact must never be represented as null.
 */
internal data class RestoreArtifactSnapshot(
    val liveDatabaseSha256: String?,
    val candidateDatabaseSha256: String?,
    val rollbackDatabaseSha256: String?,
    val activeWrappedKeySha256: String?,
    val candidateWrappedKeySha256: String?,
    val rollbackWrappedKeySha256: String?,
    val observationComplete: Boolean = true
) {
    init {
        listOf(
            liveDatabaseSha256,
            candidateDatabaseSha256,
            rollbackDatabaseSha256,
            activeWrappedKeySha256,
            candidateWrappedKeySha256,
            rollbackWrappedKeySha256
        ).filterNotNull().forEach {
            require(SHA256.matches(it)) { "Observed artifact fingerprints must be lowercase SHA-256." }
        }
    }

    internal companion object {
        private val SHA256 = Regex("^[0-9a-f]{64}$")
    }
}

internal enum class RestoreRecoveryAction {
    NO_TRANSACTION,
    WAIT_FOR_VALIDATION,
    PRESERVE_OLD_DATABASE,
    INSTALL_CANDIDATE_DATABASE,
    COMMIT_CANDIDATE_KEY,
    VERIFY_CANDIDATE_PAIR,
    CLEANUP_ROLLBACK_MATERIAL,
    FINISH_COMMIT,
    RESTORE_OLD_DATABASE,
    RESTORE_OLD_KEY,
    DISCARD_STAGED_AND_FINISH_ROLLBACK,
    FINISH_ROLLBACK,
    CANCELLED,
    REFUSE
}

/**
 * Pure, conservative crash-window planner.
 *
 * It only chooses the next coordinator operation after matching every observed artifact
 * against the fingerprints recorded in the journal. It never performs file or key operations.
 */
internal object RestoreRecoveryPlanner {
    fun plan(
        journal: RestoreJournal?,
        observed: RestoreArtifactSnapshot
    ): RestoreRecoveryAction {
        if (!observed.observationComplete) return RestoreRecoveryAction.REFUSE
        if (journal == null) {
            return if (observed.candidateDatabaseSha256 == null &&
                observed.rollbackDatabaseSha256 == null &&
                observed.candidateWrappedKeySha256 == null &&
                observed.rollbackWrappedKeySha256 == null
            ) RestoreRecoveryAction.NO_TRANSACTION else RestoreRecoveryAction.REFUSE
        }

        val oldDb = journal.previousDatabaseSha256
        val newDb = journal.candidateDatabaseSha256
        val oldKey = journal.previousWrappedKeySha256
        val newKey = journal.candidateWrappedKeySha256

        val liveOld = observed.liveDatabaseSha256 == oldDb
        val liveNew = observed.liveDatabaseSha256 == newDb
        val candidateDbNew = observed.candidateDatabaseSha256 == newDb
        val rollbackDbOld = observed.rollbackDatabaseSha256 == oldDb
        val activeOld = observed.activeWrappedKeySha256 == oldKey
        val activeNew = observed.activeWrappedKeySha256 == newKey
        val candidateKeyNew = observed.candidateWrappedKeySha256 == newKey
        val rollbackKeyOld = observed.rollbackWrappedKeySha256 == oldKey

        val noRollbackDb = observed.rollbackDatabaseSha256 == null
        val noRollbackKey = observed.rollbackWrappedKeySha256 == null
        val noCandidateDb = observed.candidateDatabaseSha256 == null
        val noCandidateKey = observed.candidateWrappedKeySha256 == null

        // A non-null artifact must be one of the exact transaction fingerprints. Never
        // infer that an unfamiliar file belongs to this transaction or may be overwritten.
        if ((observed.liveDatabaseSha256 != null && !liveOld && !liveNew) ||
            (observed.candidateDatabaseSha256 != null && !candidateDbNew) ||
            (observed.rollbackDatabaseSha256 != null && !rollbackDbOld) ||
            (observed.activeWrappedKeySha256 != null && !activeOld && !activeNew) ||
            (observed.candidateWrappedKeySha256 != null && !candidateKeyNew) ||
            (observed.rollbackWrappedKeySha256 != null && !rollbackKeyOld)
        ) return RestoreRecoveryAction.REFUSE

        return when (journal.phase) {
            RestorePhase.PREPARED ->
                if (liveOld && activeOld && candidateDbNew && candidateKeyNew &&
                    noRollbackDb && noRollbackKey
                ) RestoreRecoveryAction.WAIT_FOR_VALIDATION else RestoreRecoveryAction.REFUSE

            RestorePhase.VALIDATED ->
                if (liveOld && activeOld && candidateDbNew && candidateKeyNew &&
                    noRollbackDb && noRollbackKey
                ) RestoreRecoveryAction.PRESERVE_OLD_DATABASE else RestoreRecoveryAction.REFUSE

            RestorePhase.INSTALLING ->
                when {
                    liveOld && activeOld && candidateDbNew && candidateKeyNew &&
                        noRollbackDb && noRollbackKey ->
                        RestoreRecoveryAction.PRESERVE_OLD_DATABASE
                    observed.liveDatabaseSha256 == null && rollbackDbOld &&
                        candidateDbNew && activeOld && candidateKeyNew && noRollbackKey ->
                        RestoreRecoveryAction.INSTALL_CANDIDATE_DATABASE
                    liveNew && rollbackDbOld && activeOld && noCandidateDb &&
                        candidateKeyNew && noRollbackKey ->
                        RestoreRecoveryAction.COMMIT_CANDIDATE_KEY
                    else -> RestoreRecoveryAction.REFUSE
                }

            RestorePhase.OLD_DATABASE_PRESERVED ->
                when {
                    observed.liveDatabaseSha256 == null && rollbackDbOld &&
                        candidateDbNew && activeOld && candidateKeyNew && noRollbackKey ->
                        RestoreRecoveryAction.INSTALL_CANDIDATE_DATABASE
                    liveNew && rollbackDbOld && activeOld && noCandidateDb &&
                        candidateKeyNew && noRollbackKey ->
                        RestoreRecoveryAction.COMMIT_CANDIDATE_KEY
                    else -> RestoreRecoveryAction.REFUSE
                }

            RestorePhase.CANDIDATE_DATABASE_INSTALLED ->
                when {
                    liveNew && rollbackDbOld && activeOld && noCandidateDb &&
                        candidateKeyNew && noRollbackKey ->
                        RestoreRecoveryAction.COMMIT_CANDIDATE_KEY
                    liveNew && rollbackDbOld && activeNew && noCandidateDb &&
                        noCandidateKey && rollbackKeyOld ->
                        RestoreRecoveryAction.VERIFY_CANDIDATE_PAIR
                    else -> RestoreRecoveryAction.REFUSE
                }

            RestorePhase.CANDIDATE_KEY_COMMITTED ->
                if (liveNew && rollbackDbOld && activeNew && noCandidateDb &&
                    noCandidateKey && rollbackKeyOld
                ) RestoreRecoveryAction.VERIFY_CANDIDATE_PAIR else RestoreRecoveryAction.REFUSE

            RestorePhase.VERIFIED,
            RestorePhase.CLEANUP_PENDING ->
                if (liveNew && activeNew && noCandidateDb && noCandidateKey &&
                    (rollbackDbOld || observed.rollbackDatabaseSha256 == null) &&
                    (rollbackKeyOld || observed.rollbackWrappedKeySha256 == null)
                ) RestoreRecoveryAction.CLEANUP_ROLLBACK_MATERIAL else RestoreRecoveryAction.REFUSE

            RestorePhase.COMMITTED ->
                if (liveNew && activeNew && noCandidateDb && noCandidateKey &&
                    noRollbackDb && noRollbackKey
                ) RestoreRecoveryAction.FINISH_COMMIT else RestoreRecoveryAction.REFUSE

            RestorePhase.ROLLBACK_REQUIRED ->
                when {
                    liveOld && activeOld && noRollbackDb && noRollbackKey ->
                        RestoreRecoveryAction.DISCARD_STAGED_AND_FINISH_ROLLBACK
                    liveNew && rollbackDbOld && activeOld && candidateKeyNew && noRollbackKey ->
                        RestoreRecoveryAction.RESTORE_OLD_DATABASE
                    liveNew && rollbackDbOld && activeNew && rollbackKeyOld ->
                        RestoreRecoveryAction.RESTORE_OLD_DATABASE
                    observed.liveDatabaseSha256 == null && rollbackDbOld && activeOld &&
                        candidateDbNew && candidateKeyNew && noRollbackKey ->
                        RestoreRecoveryAction.RESTORE_OLD_DATABASE
                    observed.liveDatabaseSha256 == null && rollbackDbOld && activeNew &&
                        candidateDbNew && rollbackKeyOld ->
                        RestoreRecoveryAction.RESTORE_OLD_DATABASE
                    liveOld && activeNew && noRollbackDb && rollbackKeyOld ->
                        RestoreRecoveryAction.RESTORE_OLD_KEY
                    liveOld && activeOld && noRollbackDb && noRollbackKey ->
                        RestoreRecoveryAction.DISCARD_STAGED_AND_FINISH_ROLLBACK
                    else -> RestoreRecoveryAction.REFUSE
                }

            RestorePhase.OLD_DATABASE_RESTORED ->
                when {
                    liveOld && activeNew && noRollbackDb && rollbackKeyOld ->
                        RestoreRecoveryAction.RESTORE_OLD_KEY
                    liveOld && activeOld && noRollbackDb && noRollbackKey ->
                        RestoreRecoveryAction.DISCARD_STAGED_AND_FINISH_ROLLBACK
                    else -> RestoreRecoveryAction.REFUSE
                }

            RestorePhase.OLD_KEY_RESTORED ->
                if (liveOld && activeOld && noRollbackDb && noRollbackKey)
                    RestoreRecoveryAction.DISCARD_STAGED_AND_FINISH_ROLLBACK
                else RestoreRecoveryAction.REFUSE

            RestorePhase.ROLLED_BACK ->
                if (liveOld && activeOld && noRollbackDb && noRollbackKey)
                    RestoreRecoveryAction.FINISH_ROLLBACK
                else RestoreRecoveryAction.REFUSE
            RestorePhase.CANCELLED ->
                if (liveOld && activeOld && noRollbackDb && noRollbackKey)
                    RestoreRecoveryAction.CANCELLED
                else RestoreRecoveryAction.REFUSE
        }
    }

}
