package app.socialos

/** Small, deterministic motion policy for primary navigation feedback. */
internal object NavigationMotion {
    const val SELECTED_ICON_SCALE = 1.08f

    fun navigationIconScale(selected: Boolean, animationsEnabled: Boolean): Float =
        if (selected && animationsEnabled) SELECTED_ICON_SCALE else 1f
}
