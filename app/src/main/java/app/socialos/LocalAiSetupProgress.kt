package app.socialos

/** Completion state for the three user-controlled steps that unlock the main Local AI workflow. */
internal data class LocalAiSetupProgress(
    val conversationsImported: Boolean,
    val peopleLinked: Boolean,
    val localModelReady: Boolean
) {
    val completedSteps: Int
        get() = listOf(conversationsImported, peopleLinked, localModelReady).count { it }

    val totalSteps: Int
        get() = 3

    val isComplete: Boolean
        get() = completedSteps == totalSteps
}

internal fun localAiSetupProgress(
    conversationCount: Int,
    peopleCount: Int,
    modelReady: Boolean
): LocalAiSetupProgress = LocalAiSetupProgress(
    conversationsImported = conversationCount > 0,
    peopleLinked = peopleCount > 0,
    localModelReady = modelReady
)
