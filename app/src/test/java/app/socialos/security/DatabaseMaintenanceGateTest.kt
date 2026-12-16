package app.socialos.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

class DatabaseMaintenanceGateTest {
    @Test
    fun maintenanceWaitsForExistingAccessAndBlocksNewAccessUntilReleased() {
        val gate = DatabaseMaintenanceGate()
        val executor = Executors.newFixedThreadPool(3)
        val existingAccess = gate.acquireAccess()
        val maintenanceStarted = CountDownLatch(1)

        try {
            val maintenanceFuture = executor.submit<DatabaseMaintenanceGate.MaintenanceLease> {
                maintenanceStarted.countDown()
                gate.acquireMaintenance()
            }
            assertTrue(maintenanceStarted.await(1, TimeUnit.SECONDS))
            awaitPendingMaintainers(gate, 1)

            val laterAccessFuture = executor.submit<DatabaseMaintenanceGate.AccessLease> {
                gate.acquireAccess()
            }
            awaitPendingAccesses(gate, 1)

            assertTimeout(maintenanceFuture)
            assertTimeout(laterAccessFuture)
            assertEquals(1, gate.activeAccessCount)

            existingAccess.close()
            val maintenance = maintenanceFuture.get(1, TimeUnit.SECONDS)
            assertNotNull(maintenance)
            assertTimeout(laterAccessFuture)

            maintenance.close()
            val laterAccess = laterAccessFuture.get(1, TimeUnit.SECONDS)
            laterAccess.close()
            assertEquals(0, gate.activeAccessCount)
        } finally {
            existingAccess.close()
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    @Test
    fun leaseReleaseIsIdempotent() {
        val gate = DatabaseMaintenanceGate()
        val access = gate.acquireAccess()
        access.close()
        access.close()
        assertEquals(0, gate.activeAccessCount)

        val maintenance = gate.acquireMaintenance()
        maintenance.close()
        maintenance.close()
        assertFalse(gate.pendingMaintenanceRequests > 0)
    }

    @Test
    fun interruptedMaintenanceWaiterDoesNotLeaveTheGateClosed() {
        val gate = DatabaseMaintenanceGate()
        val access = gate.acquireAccess()
        val started = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val waiter = Thread {
            started.countDown()
            try {
                gate.acquireMaintenance()
            } catch (_: InterruptedException) {
                // Expected: interruption remains distinguishable for cancellable callers.
            } finally {
                finished.countDown()
            }
        }

        try {
            waiter.start()
            assertTrue(started.await(1, TimeUnit.SECONDS))
            awaitPendingMaintainers(gate, 1)
            waiter.interrupt()
            assertTrue(finished.await(1, TimeUnit.SECONDS))
            assertEquals(0, gate.pendingMaintenanceRequests)
        } finally {
            access.close()
            waiter.join(1_000)
        }

        val maintenance = gate.acquireMaintenance()
        maintenance.close()
        assertEquals(0, gate.activeAccessCount)
    }

    @Test
    fun interruptedAccessWaiterDoesNotCreateAnAccessLease() {
        val gate = DatabaseMaintenanceGate()
        val maintenance = gate.acquireMaintenance()
        val started = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val waiter = Thread {
            started.countDown()
            try {
                gate.acquireAccess()
            } catch (_: InterruptedException) {
                // Expected.
            } finally {
                finished.countDown()
            }
        }

        try {
            waiter.start()
            assertTrue(started.await(1, TimeUnit.SECONDS))
            awaitPendingAccesses(gate, 1)
            waiter.interrupt()
            assertTrue(finished.await(1, TimeUnit.SECONDS))
            assertEquals(0, gate.activeAccessCount)
            assertEquals(0, gate.pendingAccessRequests)
        } finally {
            maintenance.close()
            waiter.join(1_000)
        }

        val access = gate.acquireAccess()
        access.close()
        assertEquals(0, gate.activeAccessCount)
    }

    @Test
    fun multipleMaintenanceRequestsAreSerialized() {
        val gate = DatabaseMaintenanceGate()
        val executor = Executors.newFixedThreadPool(2)
        val firstStarted = CountDownLatch(1)
        val secondStarted = CountDownLatch(1)

        try {
            val firstFuture = executor.submit<DatabaseMaintenanceGate.MaintenanceLease> {
                firstStarted.countDown()
                gate.acquireMaintenance()
            }
            assertTrue(firstStarted.await(1, TimeUnit.SECONDS))
            val first = firstFuture.get(1, TimeUnit.SECONDS)

            val secondFuture = executor.submit<DatabaseMaintenanceGate.MaintenanceLease> {
                secondStarted.countDown()
                gate.acquireMaintenance()
            }
            assertTrue(secondStarted.await(1, TimeUnit.SECONDS))
            awaitPendingMaintainers(gate, 1)
            assertTimeout(secondFuture)

            first.close()
            val second = secondFuture.get(1, TimeUnit.SECONDS)
            second.close()
        } finally {
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    private fun awaitPendingMaintainers(gate: DatabaseMaintenanceGate, expected: Int) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1)
        while (gate.pendingMaintenanceRequests != expected && System.nanoTime() < deadline) {
            Thread.sleep(2)
        }
        assertEquals(expected, gate.pendingMaintenanceRequests)
    }

    private fun awaitPendingAccesses(gate: DatabaseMaintenanceGate, expected: Int) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1)
        while (gate.pendingAccessRequests != expected && System.nanoTime() < deadline) {
            Thread.sleep(2)
        }
        assertEquals(expected, gate.pendingAccessRequests)
    }

    private fun assertTimeout(future: java.util.concurrent.Future<*>) {
        try {
            future.get(40, TimeUnit.MILLISECONDS)
            throw AssertionError("Expected the operation to remain blocked.")
        } catch (_: TimeoutException) {
            // Expected while another lease owns access.
        }
    }
}