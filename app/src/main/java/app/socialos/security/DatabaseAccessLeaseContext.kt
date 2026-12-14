package app.socialos.security

import kotlinx.coroutines.ThreadContextElement
import kotlinx.coroutines.asContextElement

/**
 * Identifies both the kind of lease and the exact gate that issued it.
 *
 * A scope backed by a separately constructed gate must never be able to authorize
 * access to the process-wide Room singleton.
 */
internal object DatabaseAccessLeaseContext {
    enum class Kind { ACCESS, MAINTENANCE }

    data class LeaseMarker(
        val gate: DatabaseMaintenanceGate,
        val kind: Kind
    )

    private val held = ThreadLocal<LeaseMarker?>()

    fun accessElement(gate: DatabaseMaintenanceGate): ThreadContextElement<LeaseMarker?> =
        held.asContextElement(LeaseMarker(gate, Kind.ACCESS))

    fun maintenanceElement(gate: DatabaseMaintenanceGate): ThreadContextElement<LeaseMarker?> =
        held.asContextElement(LeaseMarker(gate, Kind.MAINTENANCE))

    /**
     * Rejects nested operations that would wait for a lease held by the same coroutine.
     * Re-entrant ACCESS inside ACCESS is safe; MAINTENANCE inside any lease and ACCESS
     * inside MAINTENANCE would otherwise wait forever for their own outer lease.
     */
    fun checkCanAcquireAccess(gate: DatabaseMaintenanceGate) {
        val marker = held.get()
        check(marker == null || marker.gate !== gate || marker.kind != Kind.MAINTENANCE) {
            "Cannot acquire database ACCESS while holding MAINTENANCE from the same gate."
        }
    }

    fun checkCanAcquireMaintenance(gate: DatabaseMaintenanceGate) {
        val marker = held.get()
        check(marker?.gate !== gate) {
            "Cannot acquire database MAINTENANCE while already holding a lease from the same gate."
        }
    }

    fun requireAccess(gate: DatabaseMaintenanceGate) {
        val marker = held.get()
        check(marker?.let { it.gate === gate && it.kind == Kind.ACCESS } == true) {
            "LocalDatabase access requires an ACCESS lease from the process-wide database gate."
        }
    }

    fun requireMaintenance(gate: DatabaseMaintenanceGate) {
        val marker = held.get()
        check(marker?.let { it.gate === gate && it.kind == Kind.MAINTENANCE } == true) {
            "This operation requires a MAINTENANCE lease from the process-wide database gate."
        }
    }

    fun isAccessHeld(): Boolean = held.get()?.kind == Kind.ACCESS

    fun isMaintenanceHeld(): Boolean = held.get()?.kind == Kind.MAINTENANCE

    fun isAccessHeld(gate: DatabaseMaintenanceGate): Boolean =
        held.get()?.let { it.gate === gate && it.kind == Kind.ACCESS } == true

    fun isMaintenanceHeld(gate: DatabaseMaintenanceGate): Boolean =
        held.get()?.let { it.gate === gate && it.kind == Kind.MAINTENANCE } == true
}
