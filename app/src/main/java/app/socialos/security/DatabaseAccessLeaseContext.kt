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
