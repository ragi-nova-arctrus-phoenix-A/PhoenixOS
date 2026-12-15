package app.socialos.intelligence

import java.util.concurrent.atomic.AtomicLong

/**
 * Identifies the newest asynchronous UI operation.
 *
 * A result may be published only while its token is current. Invalidating a token
 * prevents work started for an old selection from overwriting the active selection.
 */
internal class LatestOperationGuard {
    private val generation = AtomicLong(0L)

    fun begin(): Long = generation.incrementAndGet()

    fun invalidate(): Long = generation.incrementAndGet()

    fun isCurrent(token: Long): Boolean = generation.get() == token
}
