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
 * child work that outlives this block.
 *
 * This is an opt-in migration API. It does not yet replace [LocalDatabase.get];
 * direct callers must be migrated before maintenance is enabled.
 */
class DatabaseAccessScope(
    private val gate: DatabaseMaintenanceGate,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    suspend fun <T> withAccess(block: suspend () -> T): T = withContext(dispatcher) {
        val lease = runInterruptible { gate.acquireAccess() }
        try {
            currentCoroutineContext().ensureActive()
            withContext(DatabaseAccessLeaseContext.element()) { block() }
        } finally {
            lease.close()
        }
    }

    /**
     * Runs exclusive maintenance after active access leases drain. The lease remains
     * held across suspension, so maintenance callers must keep all database/file
     * lifecycle work inside this block.
     */
    suspend fun <T> withMaintenance(block: suspend () -> T): T = withContext(dispatcher) {
        val lease = runInterruptible { gate.acquireMaintenance() }
        try {
            currentCoroutineContext().ensureActive()
            withContext(DatabaseAccessLeaseContext.element()) { block() }
        } finally {
            lease.close()
        }
    }
}