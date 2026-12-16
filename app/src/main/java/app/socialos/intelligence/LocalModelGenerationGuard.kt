package app.socialos.intelligence

import java.util.concurrent.atomic.AtomicBoolean

/** Prevents multiple UI requests from queueing behind the same native conversation. */
internal class LocalModelGenerationGuard {
    private val active = AtomicBoolean(false)

    fun tryStart(): Boolean = active.compareAndSet(false, true)

    fun finish() {
        active.set(false)
    }
}
