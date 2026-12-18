package app.socialos.intelligence

/**
 * Conservative preflight for model loading. A model can require substantially
 * more resident memory than its on-disk size; reserve headroom for Android and
 * the rest of PhoenixOS instead of risking an avoidable low-memory crash.
 */
data class ModelMemoryDecision(
    val accepted: Boolean,
    val requiredBytes: Long,
    val availableBytes: Long,
    val explanation: String
)

object LocalModelMemoryPolicy {
    const val SYSTEM_RESERVE_BYTES = 256L * 1024L * 1024L
    const val MODEL_OVERHEAD_NUMERATOR = 3L
    const val MODEL_OVERHEAD_DENOMINATOR = 2L

    fun evaluate(
        modelBytes: Long,
        availableBytes: Long,
        lowMemory: Boolean,
        systemReserveBytes: Long = SYSTEM_RESERVE_BYTES
    ): ModelMemoryDecision {
        require(modelBytes > 0L) { "Model size must be positive." }
        require(availableBytes >= 0L) { "Available memory cannot be negative." }
        require(systemReserveBytes >= 0L) { "System reserve cannot be negative." }

        val estimatedRuntimeBytes = if (modelBytes > Long.MAX_VALUE / MODEL_OVERHEAD_NUMERATOR) {
            Long.MAX_VALUE
        } else {
            modelBytes * MODEL_OVERHEAD_NUMERATOR / MODEL_OVERHEAD_DENOMINATOR
        }
        val required = if (estimatedRuntimeBytes > Long.MAX_VALUE - systemReserveBytes) {
            Long.MAX_VALUE
        } else {
            estimatedRuntimeBytes + systemReserveBytes
        }

        // Long.MAX_VALUE is the overflow sentinel, not an attainable safe
        // threshold. Reject it even if a synthetic caller reports that much memory.
        val accepted = !lowMemory && required != Long.MAX_VALUE && availableBytes >= required
        val explanation = when {
            lowMemory -> "Android reports low-memory conditions. Close other apps and try loading the model again."
            !accepted -> "This model may need about ${formatBytes(required)} of free memory including system headroom, but Android reports ${formatBytes(availableBytes)} available. Choose a smaller quantised model or free memory first."
            else -> "Memory preflight passed with reserved headroom. Actual model compatibility is still checked during loading."
        }
        return ModelMemoryDecision(accepted, required, availableBytes, explanation)
    }

    private fun formatBytes(bytes: Long): String =
        if (bytes >= 1024L * 1024L * 1024L) "${"%.1f".format(java.util.Locale.ROOT, bytes / (1024.0 * 1024.0 * 1024.0))} GB"
        else "${"%.0f".format(java.util.Locale.ROOT, bytes / (1024.0 * 1024.0))} MB"
}


/**
 * Inference preflight after a GGUF model is already resident. Requiring the
 * full model allocation a second time would incorrectly reject phones whose
 * remaining free memory is lower than the model's disk size.
 */
internal object GgufInferenceMemoryPolicy {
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
            lowMemory -> "Android reports low-memory conditions. Close other apps before continuing GGUF inference."
            !accepted -> "GGUF inference needs at least ${reserve / (1024L * 1024L)} MB of free memory after model loading, but Android reports ${availableBytes / (1024L * 1024L)} MB. Close other apps or unload the model."
            else -> "Inference memory reserve is available."
        }
        return ModelMemoryDecision(accepted, reserve, availableBytes, explanation)
    }
}
