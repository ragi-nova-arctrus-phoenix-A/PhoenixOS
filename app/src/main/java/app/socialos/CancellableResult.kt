package app.socialos

import kotlinx.coroutines.CancellationException

/**
 * Like runCatching, but preserves structured cancellation instead of turning it into
 * an ordinary failed Result. Use only from a coroutine.
 */
internal suspend fun <T> runCatchingCancellable(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Throwable) {
    Result.failure(error)
}
