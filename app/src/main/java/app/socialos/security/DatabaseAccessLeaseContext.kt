package app.socialos.security

import kotlinx.coroutines.ThreadContextElement
import kotlinx.coroutines.asContextElement

/**
 * Identifies the kind of process-wide database lease currently held by this coroutine.
 *
 * The marker follows suspension and dispatcher changes and restores the previous
 * thread-local value on exit. It is an accessor admission guard, not permission to
 * retain a database or DAO beyond the lease scope.
 */
internal object DatabaseAccessLeaseContext {
    enum class Kind { NONE, ACCESS, MAINTENANCE }

    private val held = ThreadLocal.withInitial { Kind.NONE }

    fun accessElement(): ThreadContextElement<Kind> = held.asContextElement(Kind.ACCESS)

    fun maintenanceElement(): ThreadContextElement<Kind> = held.asContextElement(Kind.MAINTENANCE)

    fun requireAccess() {
        check(held.get() == Kind.ACCESS) {
            "LocalDatabase access requires an active database access lease."
        }
    }

    fun requireMaintenance() {
        check(held.get() == Kind.MAINTENANCE) {
            "This operation requires an active database maintenance lease."
        }
    }

    fun isAccessHeld(): Boolean = held.get() == Kind.ACCESS

    fun isMaintenanceHeld(): Boolean = held.get() == Kind.MAINTENANCE
}
