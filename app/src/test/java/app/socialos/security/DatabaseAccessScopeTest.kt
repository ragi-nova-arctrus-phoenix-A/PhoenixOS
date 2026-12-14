package app.socialos.security

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseAccessScopeTest {
    @Test
    fun accessLeaseSpansSuspensionAndMaintenanceWaitsForIt() = runBlocking {
        val gate = DatabaseMaintenanceGate()
        val scope = DatabaseAccessScope(gate, Dispatchers.Default)
        val entered = CompletableDeferred<Unit>()
        val finishAccess = CompletableDeferred<Unit>()

        val access = async {
            scope.withAccess {
                entered.complete(Unit)
                finishAccess.await()
            }
        }
        entered.await()
        assertEquals(1, gate.activeAccessCount)

        val maintenanceEntered = CompletableDeferred<Unit>()
        val maintenance = async {
            scope.withMaintenance {
                maintenanceEntered.complete(Unit)
            }
        }
        awaitPendingMaintenance(gate)

        assertFalse(maintenanceEntered.isCompleted)
        finishAccess.complete(Unit)
        access.await()
        maintenance.await()

        assertTrue(maintenanceEntered.isCompleted)
        assertEquals(0, gate.activeAccessCount)
        assertEquals(0, gate.pendingMaintenanceRequests)
    }

    @Test
    fun cancellationWhileWaitingForAccessDoesNotLeakLeaseOrBlockFutureWork() = runBlocking {
        val gate = DatabaseMaintenanceGate()
        val scope = DatabaseAccessScope(gate, Dispatchers.Default)
        val maintenance = gate.acquireMaintenance()

        val waitingAccess = async {
            scope.withAccess { error("Access must not begin while maintenance is active.") }
        }
        awaitPendingAccess(gate)
        waitingAccess.cancelAndJoin()
        maintenance.close()

        val completed = scope.withAccess { true }
        assertTrue(completed)
        assertEquals(0, gate.activeAccessCount)
        assertEquals(0, gate.pendingAccessRequests)
    }

    @Test
    fun cancellationWhileWaitingForMaintenanceDoesNotLeaveRequestsQueued() = runBlocking {
        val gate = DatabaseMaintenanceGate()
        val scope = DatabaseAccessScope(gate, Dispatchers.Default)
        val access = gate.acquireAccess()

        val waitingMaintenance = async {
            scope.withMaintenance { error("Maintenance must not begin while access is active.") }
        }
        awaitPendingMaintenance(gate)
        waitingMaintenance.cancelAndJoin()
        access.close()

        assertEquals(0, gate.pendingMaintenanceRequests)
        assertTrue(scope.withAccess { true })
    }

    @Test
    fun exceptionInsideAccessBlockAlwaysReleasesLease() = runBlocking {
        val gate = DatabaseMaintenanceGate()
        val scope = DatabaseAccessScope(gate, Dispatchers.Default)

        try {
            scope.withAccess<Unit> {
                throw IllegalStateException("expected test failure")
            }
        } catch (_: IllegalStateException) {
            // Expected.
        }

        assertEquals(0, gate.activeAccessCount)
    }

    @Test
    fun cancellationDuringSuspendedAccessReleasesLease() = runBlocking {
        val gate = DatabaseMaintenanceGate()
        val scope = DatabaseAccessScope(gate, Dispatchers.Default)
        val entered = CompletableDeferred<Unit>()
        val neverFinish = CompletableDeferred<Unit>()

        val work = async {
            scope.withAccess {
                entered.complete(Unit)
                neverFinish.await()
            }
        }
        entered.await()
        assertEquals(1, gate.activeAccessCount)

        work.cancelAndJoin()
        assertEquals(0, gate.activeAccessCount)
        assertTrue(scope.withAccess { true })
    }

    @Test
    fun cancellationDuringSuspendedMaintenanceReleasesExclusiveLease() = runBlocking {
        val gate = DatabaseMaintenanceGate()
        val scope = DatabaseAccessScope(gate, Dispatchers.Default)
        val entered = CompletableDeferred<Unit>()
        val neverFinish = CompletableDeferred<Unit>()

        val work = async {
            scope.withMaintenance {
                entered.complete(Unit)
                neverFinish.await()
            }
        }
        entered.await()
        work.cancelAndJoin()

        assertTrue(scope.withAccess { true })
        assertEquals(0, gate.activeAccessCount)
        assertEquals(0, gate.pendingMaintenanceRequests)
    }


    @Test
    fun leaseMarkerFollowsSuspensionAndDispatcherChangesAndCoversMaintenance() = runBlocking {
        val scope = DatabaseAccessScope(DatabaseMaintenanceGate(), Dispatchers.Default)
        assertFalse(DatabaseAccessLeaseContext.isHeld())

        try {
            DatabaseAccessLeaseContext.requireHeld()
            throw AssertionError("Database access must be rejected outside a lease.")
        } catch (_: IllegalStateException) {
            // Expected.
        }

        scope.withAccess {
            assertTrue(DatabaseAccessLeaseContext.isHeld())
            delay(5)
            withContext(Dispatchers.IO) {
                assertTrue(DatabaseAccessLeaseContext.isHeld())
                DatabaseAccessLeaseContext.requireHeld()
            }
        }
        assertFalse(DatabaseAccessLeaseContext.isHeld())

        scope.withMaintenance {
            assertTrue(DatabaseAccessLeaseContext.isHeld())
            withContext(Dispatchers.Default) {
                assertTrue(DatabaseAccessLeaseContext.isHeld())
            }
        }
        assertFalse(DatabaseAccessLeaseContext.isHeld())
    }

    @Test
    fun leaseMarkerIsRestoredAfterExceptionAndCancellation() = runBlocking {
        val scope = DatabaseAccessScope(DatabaseMaintenanceGate(), Dispatchers.Default)

        try {
            scope.withAccess {
                assertTrue(DatabaseAccessLeaseContext.isHeld())
                throw IllegalStateException("expected test failure")
            }
        } catch (_: IllegalStateException) {
            // Expected.
        }
        assertFalse(DatabaseAccessLeaseContext.isHeld())

        val entered = CompletableDeferred<Unit>()
        val neverFinish = CompletableDeferred<Unit>()
        val work = async {
            scope.withAccess {
                assertTrue(DatabaseAccessLeaseContext.isHeld())
                entered.complete(Unit)
                neverFinish.await()
            }
        }
        entered.await()
        work.cancelAndJoin()
        assertFalse(DatabaseAccessLeaseContext.isHeld())

        assertTrue(scope.withAccess { DatabaseAccessLeaseContext.isHeld() })
        assertFalse(DatabaseAccessLeaseContext.isHeld())
    }

    private suspend fun awaitPendingMaintenance(gate: DatabaseMaintenanceGate) {
        withTimeout(1_000) {
            while (gate.pendingMaintenanceRequests == 0) delay(1)
        }
    }

    private suspend fun awaitPendingAccess(gate: DatabaseMaintenanceGate) {
        withTimeout(1_000) {
            while (gate.pendingAccessRequests == 0) delay(1)
        }
    }
}
