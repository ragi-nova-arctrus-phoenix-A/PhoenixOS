package app.socialos

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationMotionTest {
    @Test
    fun selectedNavigationIconUsesSubtleScaleWhenAnimationsAreEnabled() {
        assertEquals(1.08f, NavigationMotion.navigationIconScale(selected = true, animationsEnabled = true), 0.0001f)
    }

    @Test
    fun unselectedNavigationIconKeepsItsBaseScale() {
        assertEquals(1f, NavigationMotion.navigationIconScale(selected = false, animationsEnabled = true), 0.0001f)
    }

    @Test
    fun disabledSystemAnimationsKeepEveryIconAtBaseScale() {
        assertEquals(1f, NavigationMotion.navigationIconScale(selected = true, animationsEnabled = false), 0.0001f)
    }
}
