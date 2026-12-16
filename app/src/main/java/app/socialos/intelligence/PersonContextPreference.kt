package app.socialos.intelligence

/** Explicit user control for including person-profile notes in cross-chat Local AI prompts. */
object PersonContextPreference {
    const val STORAGE_KEY = "include_person_insights"
    const val DEFAULT_ENABLED = true

    fun decode(stored: Boolean?): Boolean = stored ?: DEFAULT_ENABLED
}
