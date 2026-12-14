package app.socialos.security

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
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
    fun maintenanceInsideAccessFailsFastInsteadOfWaitingForItsOwnLease() = runBlocking {
        val gate = DatabaseMaintenanceGate()
        val scope = DatabaseAccessScope(gate, Dispatchers.Default)

        scope.withAccess {
            val error = runCatching {
                withTimeout(1_000) {
                    scope.withMaintenance { error("Nested maintenance must never run.") }
                }
            }.exceptionOrNull()

            assertTrue(error is IllegalStateException)
            assertEquals(1, gate.activeAccessCount)
            assertEquals(0, gate.pendingMaintenanceRequests)
        }

        assertEquals(0, gate.activeAccessCount)
        assertTrue(scope.withMaintenance { true })
    }

    @Test
    fun accessInsideMaintenanceFailsFastInsteadOfWaitingForItsOwnLease() = runBlocking {
        val gate = DatabaseMaintenanceGate()
        val scope = DatabaseAccessScope(gate, Dispatchers.Default)

        scope.withMaintenance {
            val error = runCatching {
                withTimeout(1_000) {
                    scope.withAccess { error("Nested access must never run.") }
                }
            }.exceptionOrNull()

            assertTrue(error is IllegalStateException)
            assertEquals(0, gate.pendingAccessRequests)
        }

        assertTrue(scope.withAccess { true })
    }

    @Test
    fun nestedMaintenanceFailsFastInsteadOfDeadlocking() = runBlocking {
        val gate = DatabaseMaintenanceGate()
        val scope = DatabaseAccessScope(gate, Dispatchers.Default)

        scope.withMaintenance {
            val error = runCatching {
                withTimeout(1_000) {
                    scope.withMaintenance { error("Nested maintenance must never run.") }
                }
            }.exceptionOrNull()

            assertTrue(error is IllegalStateException)
            assertEquals(0, gate.pendingMaintenanceRequests)
        }

        assertTrue(scope.withMaintenance { true })
    }

    @Test
    fun detachedChildCannotReuseExpiredAccessLeaseMarker() = runBlocking {
        val gate = DatabaseMaintenanceGate()
        val scope = DatabaseAccessScope(gate, Dispatchers.Default)
        val continueChild = CompletableDeferred<Unit>()
        val childResult = CompletableDeferred<Boolean>()
        lateinit var detachedChild: kotlinx.coroutines.Job

        scope.withAccess {
            val inheritedContext = currentCoroutineContext().minusKey(Job)
            detachedChild = CoroutineScope(inheritedContext).launch {
                continueChild.await()
                val rejectedExpiredMarker = runCatching {
                    DatabaseAccessLeaseContext.requireAccess(gate)
                }.exceptionOrNull() is IllegalStateException

                // An expired inherited marker must not block a fresh, valid lease.
                val freshLeaseWorks = scope.withAccess {
                    DatabaseAccessLeaseContext.requireAccess(gate)
                    true
                }
                childResult.complete(rejectedExpiredMarker && freshLeaseWorks)
            }
        }

        assertEquals(0, gate.activeAccessCount)
        continueChild.complete(Unit)
        withTimeout(1_000) { detachedChild.join() }
        assertTrue(withTimeout(1_000) { childResult.await() })
        assertEquals(0, gate.activeAccessCount)
    }

    @Test
    fun detachedChildCannotReuseExpiredMaintenanceLeaseMarker() = runBlocking {
        val gate = DatabaseMaintenanceGate()
        val scope = DatabaseAccessScope(gate, Dispatchers.Default)
        val continueChild = CompletableDeferred<Unit>()
        val childResult = CompletableDeferred<Boolean>()
        lateinit var detachedChild: Job

        scope.withMaintenance {
            val inheritedContext = currentCoroutineContext().minusKey(Job)
            detachedChild = CoroutineScope(inheritedContext).launch {
                continueChild.await()
                val rejectedExpiredMarker = runCatching {
                    DatabaseAccessLeaseContext.requireMaintenance(gate)
                }.exceptionOrNull() is IllegalStateException

                val freshMaintenanceWorks = scope.withMaintenance {
                    DatabaseAccessLeaseContext.requireMaintenance(gate)
                    true
                }
                childResult.complete(rejectedExpiredMarker && freshMaintenanceWorks)
            }
        }

        continueChild.complete(Unit)
        withTimeout(1_000) { detachedChild.join() }
        assertTrue(withTimeout(1_000) { childResult.await() })
        assertEquals(0, gate.pendingMaintenanceRequests)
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
        val gate = DatabaseMaintenanceGate()
        val scope = DatabaseAccessScope(gate, Dispatchers.Default)
        assertFalse(DatabaseAccessLeaseContext.isAccessHeld())

        try {
            DatabaseAccessLeaseContext.requireAccess(gate)
            throw AssertionError("Database access must be rejected outside a lease.")
        } catch (_: IllegalStateException) {
            // Expected.
        }

        scope.withAccess {
            assertTrue(DatabaseAccessLeaseContext.isAccessHeld())
            delay(5)
            withContext(Dispatchers.IO) {
                assertTrue(DatabaseAccessLeaseContext.isAccessHeld())
                DatabaseAccessLeaseContext.requireAccess(gate)
            }
        }
        assertFalse(DatabaseAccessLeaseContext.isAccessHeld())

        scope.withMaintenance {
            assertTrue(DatabaseAccessLeaseContext.isMaintenanceHeld())
            withContext(Dispatchers.Default) {
                assertTrue(DatabaseAccessLeaseContext.isMaintenanceHeld())
                DatabaseAccessLeaseContext.requireMaintenance(gate)
            }
            try {
                DatabaseAccessLeaseContext.requireAccess(gate)
                throw AssertionError("Maintenance must not authorize Room access.")
            } catch (_: IllegalStateException) {
                // Expected: maintenance is exclusive and must not open/use Room.
            }
        }
        assertFalse(DatabaseAccessLeaseContext.isAccessHeld())
        assertFalse(DatabaseAccessLeaseContext.isMaintenanceHeld())
    }

    @Test
    fun aSeparatelyConstructedGateCannotAuthorizeProcessRoomAccess() = runBlocking {
        val separateScope = DatabaseAccessScope(DatabaseMaintenanceGate(), Dispatchers.Default)
        var rejected = false
        separateScope.withAccess {
            try {
                DatabaseAccess.requireAccess()
            } catch (_: IllegalStateException) {
                rejected = true
            }
        }
        assertTrue(rejected)
    }

    @Test
    fun leaseMarkerIsRestoredAfterExceptionAndCancellation() = runBlocking {
        val scope = DatabaseAccessScope(DatabaseMaintenanceGate(), Dispatchers.Default)

        try {
            scope.withAccess {
                assertTrue(DatabaseAccessLeaseContext.isAccessHeld())
                throw IllegalStateException("expected test failure")
            }
        } catch (_: IllegalStateException) {
            // Expected.
        }
        assertFalse(DatabaseAccessLeaseContext.isAccessHeld())

        val entered = CompletableDeferred<Unit>()
        val neverFinish = CompletableDeferred<Unit>()
        val work = async {
            scope.withAccess {
                assertTrue(DatabaseAccessLeaseContext.isAccessHeld())
                entered.complete(Unit)
                neverFinish.await()
            }
        }
        entered.await()
        work.cancelAndJoin()
        assertFalse(DatabaseAccessLeaseContext.isAccessHeld())

        assertTrue(scope.withAccess { DatabaseAccessLeaseContext.isAccessHeld() })
        assertFalse(DatabaseAccessLeaseContext.isAccessHeld())
    }

    @Test
    fun localDatabaseCloseHookRejectsOrdinaryProcessAccessLease() = runBlocking {
        var rejected = false
        DatabaseAccess.scope.withAccess {
            try {
                LocalDatabase.closeForMaintenance()
            } catch (_: IllegalStateException) {
                rejected = true
            }
        }
        assertTrue(rejected)
    }

    @Test
    fun localDatabaseCloseHookAcceptsExclusiveProcessMaintenanceLease() = runBlocking {
        DatabaseAccess.scope.withMaintenance {
            LocalDatabase.closeForMaintenance()
        }
        assertFalse(DatabaseAccessLeaseContext.isMaintenanceHeld())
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
