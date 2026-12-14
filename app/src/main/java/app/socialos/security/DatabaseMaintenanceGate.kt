package app.socialos.security

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Process-local admission gate for database work.
 *
 * Every database operation must hold an [AccessLease] for its complete lifetime,
 * including Flow collection and coroutine suspension. A maintenance lease prevents
 * new readers and waits for all existing leases to drain.
 *
 * This class deliberately does not close Room or move database files. Those actions
 * belong to a coordinator that owns the Room lifecycle after all callers are migrated
 * to lease-scoped access.
 */
class DatabaseMaintenanceGate {
    private val monitor = Object()
    private var activeAccesses = 0
    private var waitingMaintainers = 0
    private var maintenanceActive = false

    internal val pendingMaintenanceRequests: Int
        get() = synchronized(monitor) { waitingMaintainers }

    internal val activeAccessCount: Int
        get() = synchronized(monitor) { activeAccesses }

    fun acquireAccess(): AccessLease {
        synchronized(monitor) {
            while (maintenanceActive || waitingMaintainers > 0) {
                monitor.wait()
            }
            activeAccesses += 1
            return AccessLease(this)
        }
    }

    fun acquireMaintenance(): MaintenanceLease {
        synchronized(monitor) {
            waitingMaintainers += 1
            try {
                while (maintenanceActive || activeAccesses > 0) {
                    monitor.wait()
                }
                waitingMaintainers -= 1
                maintenanceActive = true
                return MaintenanceLease(this)
            } catch (interrupted: InterruptedException) {
                waitingMaintainers -= 1
                monitor.notifyAll()
                Thread.currentThread().interrupt()
                throw IllegalStateException(
                    "Interrupted while waiting for database maintenance access.",
                    interrupted
                )
            }
        }
    }

    private fun releaseAccess() {
        synchronized(monitor) {
            check(activeAccesses > 0) { "No database access lease is active." }
            activeAccesses -= 1
            monitor.notifyAll()
        }
    }

    private fun releaseMaintenance() {
        synchronized(monitor) {
            check(maintenanceActive) { "Database maintenance is not active." }
            maintenanceActive = false
            monitor.notifyAll()
        }
    }

    class AccessLease internal constructor(
        private val gate: DatabaseMaintenanceGate
    ) : AutoCloseable {
        private val released = AtomicBoolean(false)

        override fun close() {
            if (released.compareAndSet(false, true)) gate.releaseAccess()
        }
    }

    class MaintenanceLease internal constructor(
        private val gate: DatabaseMaintenanceGate
    ) : AutoCloseable {
        private val released = AtomicBoolean(false)

        override fun close() {
            if (released.compareAndSet(false, true)) gate.releaseMaintenance()
        }
    }
}
