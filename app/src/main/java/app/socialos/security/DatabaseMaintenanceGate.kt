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
    private var waitingAccesses = 0
    private var waitingMaintainers = 0
    private var maintenanceActive = false

    internal val pendingMaintenanceRequests: Int
        get() = lock.withLock { waitingMaintainers }

    internal val pendingAccessRequests: Int
        get() = lock.withLock { waitingAccesses }

    internal val activeAccessCount: Int
        get() = lock.withLock { activeAccesses }

    fun acquireAccess(): AccessLease {
        lock.lock()
        var queued = false
        try {
            while (maintenanceActive || waitingMaintainers > 0) {
                if (!queued) {
                    waitingAccesses += 1
                    queued = true
                }
                awaitChange()
            }
            if (queued) waitingAccesses -= 1
            activeAccesses += 1
            return AccessLease(this)
        } catch (interrupted: InterruptedException) {
            if (queued) {
                waitingAccesses -= 1
                changed.signalAll()
            }
            throw interrupted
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
        } catch (interrupted: InterruptedException) {
            waitingMaintainers -= 1
            changed.signalAll()
            throw interrupted
        } finally {
            lock.unlock()
        }
    }

    /**
     * Keep InterruptedException intact so coroutine callers using runInterruptible
     * can translate thread interruption into structured cancellation.
     */
    private fun awaitChange() {
        changed.await()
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