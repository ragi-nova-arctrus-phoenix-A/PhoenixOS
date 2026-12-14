package app.socialos.security

import kotlinx.coroutines.ThreadContextElement
import kotlinx.coroutines.asContextElement

/**
 * Marks coroutine execution that currently owns a database access or maintenance lease.
 *
 * The marker follows coroutine dispatcher changes and suspension, and restores the
 * previous thread-local value when the coroutine leaves the lease scope. It is an
 * accessor guard, not permission to retain a database or DAO beyond that scope.
 */
internal object DatabaseAccessLeaseContext {
    private val held = ThreadLocal.withInitial { false }

    fun element(): ThreadContextElement<Boolean> = held.asContextElement(true)

    fun requireHeld() {
        check(held.get()) {
            "LocalDatabase access requires an active DatabaseAccessScope lease."
        }
    }

    fun isHeld(): Boolean = held.get()
}
