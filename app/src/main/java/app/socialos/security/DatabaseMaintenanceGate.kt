package app.socialos.security

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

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
    private val lock = ReentrantLock(true)
    private val changed = lock.newCondition()
    private var activeAccesses = 0
    private var waitingMaintainers = 0
    private var maintenanceActive = false

    internal val pendingMaintenanceRequests: Int
        get() = lock.withLock { waitingMaintainers }

    internal val activeAccessCount: Int
        get() = lock.withLock { activeAccesses }

    fun acquireAccess(): AccessLease {
        lock.lock()
        try {
            while (maintenanceActive || waitingMaintainers > 0) {
                awaitChange()
            }
            activeAccesses += 1
            return AccessLease(this)
        } finally {
            lock.unlock()
        }
    }

    fun acquireMaintenance(): MaintenanceLease {
        lock.lock()
        waitingMaintainers += 1
        try {
            while (maintenanceActive || activeAccesses > 0) {
                awaitChange()
            }
            waitingMaintainers -= 1
            maintenanceActive = true
            return MaintenanceLease(this)
        } catch (interrupted: IllegalStateException) {
            waitingMaintainers -= 1
            changed.signalAll()
            throw interrupted
        } finally {
            lock.unlock()
        }
    }

    private fun awaitChange() {
        try {
            changed.await()
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IllegalStateException(
                "Interrupted while waiting for database access.",
                interrupted
            )
        }
    }

    private fun releaseAccess() {
        lock.withLock {
            check(activeAccesses > 0) { "No database access lease is active." }
            activeAccesses -= 1
            changed.signalAll()
        }
    }

    private fun releaseMaintenance() {
        lock.withLock {
            check(maintenanceActive) { "Database maintenance is not active." }
            maintenanceActive = false
            changed.signalAll()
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
