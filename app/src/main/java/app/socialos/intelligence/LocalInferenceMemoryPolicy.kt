package app.socialos.intelligence

/**
 * Runtime memory guard used after a model is already resident. Do not require
 * the model's on-disk size to be available a second time: Android's available
 * memory already reflects the resident allocation. Keep headroom for Compose,
 * Room, imports and the rest of the OS, and reject Android low-memory state.
 */
internal object LocalInferenceMemoryPolicy {
    const val MINIMUM_FREE_BYTES = 512L * 1024L * 1024L

    fun evaluate(
        availableBytes: Long,
        lowMemory: Boolean,
        totalMemoryBytes: Long
    ): ModelMemoryDecision {
        require(availableBytes >= 0L) { "Available memory cannot be negative." }
        require(totalMemoryBytes >= 0L) { "Total memory cannot be negative." }

        val reserve = maxOf(MINIMUM_FREE_BYTES, totalMemoryBytes / 12L)
        val accepted = !lowMemory && availableBytes >= reserve
        val explanation = when {
            lowMemory -> "Android reports low-memory conditions. Close other apps before continuing local inference."
            !accepted -> "Local inference needs at least ${reserve / (1024L * 1024L)} MB of free memory after model loading, but Android reports ${availableBytes / (1024L * 1024L)} MB. Close other apps or unload the model."
            else -> "Inference memory reserve is available."
        }
        return ModelMemoryDecision(accepted, reserve, availableBytes, explanation)
    }
}
