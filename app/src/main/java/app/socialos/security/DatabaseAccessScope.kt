package app.socialos.security

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/**
 * Coroutine-safe boundary for work that must participate in the process-wide
 * database maintenance gate.
 *
 * The lease spans the entire suspend block, including DAO suspension and Flow
 * collection performed inside it. Callers must not return DAO instances or start
 * child work that outlives this block. The authorization marker is shared with
 * inherited coroutine contexts and revoked before the lease is released, so a
 * detached child cannot use an expired marker to obtain new Room access.
 *
 * Production access is enforced at [LocalDatabase.get]; callers must keep all DAO
 * use inside this scope and must not retain database references after it exits.
 */
class DatabaseAccessScope(
    private val gate: DatabaseMaintenanceGate,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    suspend fun <T> withAccess(block: suspend () -> T): T = withContext(dispatcher) {
        DatabaseAccessLeaseContext.checkCanAcquireAccess(gate)
        val lease = runInterruptible { gate.acquireAccess() }
        val marker = DatabaseAccessLeaseContext.newAccessMarker(gate)
        try {
            currentCoroutineContext().ensureActive()
            withContext(DatabaseAccessLeaseContext.accessElement(marker)) { block() }
        } finally {
            // Child coroutines can inherit the context element. Revoke the shared
            // marker before releasing the lease so detached children cannot keep
            // authorisation after this scope exits.
            marker.deactivate()
            lease.close()
        }
    }

    /**
     * Runs exclusive maintenance after active access leases drain. The lease remains
     * held across suspension, so maintenance callers must keep all database/file
     * lifecycle work inside this block.
     */
    suspend fun <T> withMaintenance(block: suspend () -> T): T = withContext(dispatcher) {
        DatabaseAccessLeaseContext.checkCanAcquireMaintenance(gate)
        val lease = runInterruptible { gate.acquireMaintenance() }
        val marker = DatabaseAccessLeaseContext.newMaintenanceMarker(gate)
        try {
            currentCoroutineContext().ensureActive()
            withContext(DatabaseAccessLeaseContext.maintenanceElement(marker)) { block() }
        } finally {
            marker.deactivate()
            lease.close()
        }
    }
}