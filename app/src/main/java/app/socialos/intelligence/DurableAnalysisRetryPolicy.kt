package app.socialos.intelligence

/**
 * Shared retry schedule for durable local analysis queues.
 *
 * The SQL queue predicates mirror this schedule: the first failed attempt waits two
 * minutes, subsequent failures back off exponentially, and retries cap at six hours.
 * Retry rows are also rotated to the queue tail when failure is recorded so one bad
 * conversation/person cannot starve unrelated work.
 */
internal object DurableAnalysisRetryPolicy {
    const val MAX_ATTEMPTS_BEFORE_CAP = 8
    const val MAX_DELAY_MILLIS = 6 * 60 * 60 * 1_000L

    fun delayMillis(attemptCount: Int): Long {
        if (attemptCount <= 0) return 0L
        if (attemptCount >= MAX_ATTEMPTS_BEFORE_CAP) return MAX_DELAY_MILLIS
        return 60_000L * (1L shl attemptCount)
    }

    fun isEligible(attemptCount: Int, lastAttemptAt: Long, now: Long): Boolean {
        if (attemptCount <= 0) return true
        val delay = delayMillis(attemptCount)
        return now >= lastAttemptAt && now - lastAttemptAt >= delay
    }
}
