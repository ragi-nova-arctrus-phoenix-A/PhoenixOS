package app.socialos.security

/**
 * Immutable, secret-free description of one encrypted database restore.
 *
 * This is deliberately a pure state model. It does not perform file operations, write a
 * journal, close Room, or promote Keystore material. Those effects belong to a coordinator
 * that must reconcile this phase with observed file/key fingerprints after process death.
 */
internal data class RestoreJournal(
    val transactionId: String,
    val phase: RestorePhase,
    val previousDatabaseSha256: String,
    val candidateDatabaseSha256: String,
    val previousWrappedKeySha256: String,
    val candidateWrappedKeySha256: String,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val formatVersion: Int = CURRENT_FORMAT_VERSION
) {
    init {
        require(formatVersion == CURRENT_FORMAT_VERSION) { "Unsupported restore journal version." }
        require(transactionId.isNotBlank()) { "A restore transaction ID is required." }
        requireSha256(previousDatabaseSha256, "previous database")
        requireSha256(candidateDatabaseSha256, "candidate database")
        requireSha256(previousWrappedKeySha256, "previous wrapped key")
        requireSha256(candidateWrappedKeySha256, "candidate wrapped key")
        require(createdAtEpochMillis >= 0L) { "Creation time cannot be negative." }
        require(updatedAtEpochMillis >= createdAtEpochMillis) { "Update time cannot precede creation time." }
    }

    /**
     * Returns a new journal only for an explicitly permitted transition.
     * Timestamps are monotonic so replayed writes cannot move the record backwards in time.
     */
    fun transitionTo(next: RestorePhase, atEpochMillis: Long): RestoreJournal {
        require(atEpochMillis >= updatedAtEpochMillis) { "Restore journal timestamps must be monotonic." }
        require(next in ALLOWED_TRANSITIONS.getValue(phase)) {
            "Illegal restore transition: $phase -> $next."
        }
        return copy(phase = next, updatedAtEpochMillis = atEpochMillis)
    }

    companion object {
        const val CURRENT_FORMAT_VERSION = 1

        private val SHA256 = Regex("^[0-9a-f]{64}$")

        private val ALLOWED_TRANSITIONS = mapOf(
            RestorePhase.PREPARED to setOf(RestorePhase.VALIDATED, RestorePhase.CANCELLED),
            RestorePhase.VALIDATED to setOf(RestorePhase.INSTALLING, RestorePhase.CANCELLED),
            RestorePhase.INSTALLING to setOf(
                RestorePhase.OLD_DATABASE_PRESERVED,
                RestorePhase.ROLLBACK_REQUIRED
            ),
            RestorePhase.OLD_DATABASE_PRESERVED to setOf(
                RestorePhase.CANDIDATE_DATABASE_INSTALLED,
                RestorePhase.ROLLBACK_REQUIRED
            ),
            RestorePhase.CANDIDATE_DATABASE_INSTALLED to setOf(
                RestorePhase.CANDIDATE_KEY_COMMITTED,
                RestorePhase.ROLLBACK_REQUIRED
            ),
            RestorePhase.CANDIDATE_KEY_COMMITTED to setOf(
                RestorePhase.VERIFIED,
                RestorePhase.ROLLBACK_REQUIRED
            ),
            RestorePhase.ROLLBACK_REQUIRED to setOf(RestorePhase.OLD_DATABASE_RESTORED),
            RestorePhase.OLD_DATABASE_RESTORED to setOf(RestorePhase.OLD_KEY_RESTORED),
            RestorePhase.OLD_KEY_RESTORED to setOf(RestorePhase.ROLLED_BACK),
            RestorePhase.VERIFIED to setOf(RestorePhase.CLEANUP_PENDING),
            RestorePhase.CLEANUP_PENDING to setOf(RestorePhase.COMMITTED),
            RestorePhase.COMMITTED to emptySet(),
            RestorePhase.ROLLED_BACK to emptySet(),
            RestorePhase.CANCELLED to emptySet()
        )

        private fun requireSha256(value: String, label: String) {
            require(SHA256.matches(value)) { "The $label fingerprint must be a lowercase SHA-256 hex digest." }
        }
    }
}

internal enum class RestorePhase {
    PREPARED,
    VALIDATED,
    INSTALLING,
    OLD_DATABASE_PRESERVED,
    CANDIDATE_DATABASE_INSTALLED,
    CANDIDATE_KEY_COMMITTED,
    VERIFIED,
    CLEANUP_PENDING,
    COMMITTED,
    ROLLBACK_REQUIRED,
    OLD_DATABASE_RESTORED,
    OLD_KEY_RESTORED,
    ROLLED_BACK,
    CANCELLED
}
