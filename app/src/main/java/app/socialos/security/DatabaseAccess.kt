package app.socialos.security

/**
 * Shared process-wide database admission gate and coroutine scope.
 *
 * Every migrated production caller must use this exact scope. Maintenance must
 * remain disabled until all database access paths have been migrated and audited.
 */
object DatabaseAccess {
    private val gate = DatabaseMaintenanceGate()

    val scope: DatabaseAccessScope = DatabaseAccessScope(gate)
}
