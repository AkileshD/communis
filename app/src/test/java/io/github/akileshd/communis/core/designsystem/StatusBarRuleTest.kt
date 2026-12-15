package io.github.akileshd.communis.core.designsystem

import io.github.akileshd.communis.core.designsystem.component.StatusBarRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** DECISIONS.md #153 b, #180. */
class StatusBarRuleTest {
    private val bar = 63

    @Test fun lightIconsWhileTheFieldIsUnderTheBar() {
        assertTrue(StatusBarRule.iconsLight(fieldBottomPx = 1024, statusBarPx = bar, darkTheme = false))
        assertTrue("just more than half the bar still covered", StatusBarRule.iconsLight(32, bar, darkTheme = false))
    }

    @Test fun lightThemeGetsDarkIconsOncePaperIsUnderTheBar() {
        assertFalse("exactly half", StatusBarRule.iconsLight(31, 62, darkTheme = false))
        assertFalse(StatusBarRule.iconsLight(10, bar, darkTheme = false))
        assertFalse("hero scrolled far away", StatusBarRule.iconsLight(-5000, bar, darkTheme = false))
    }

    @Test fun darkThemeIsAlwaysLight() {
        listOf(1024, 32, 0, -5000).forEach { assertTrue(StatusBarRule.iconsLight(it, bar, darkTheme = true)) }
    }

    @Test fun noFieldMeansTheThemeDecides() {
        // Loading / missing entry: no field (0) → the theme's icons.
        assertFalse(StatusBarRule.iconsLight(0, bar, darkTheme = false))
        assertTrue(StatusBarRule.iconsLight(0, bar, darkTheme = true))
    }

    @Test fun theScreenOnTopDecides() {
        // Entry view scrolled to Paper (dark icons) under a quote card that wants light ones.
        assertTrue(StatusBarRule.resolve(listOf(false, true), themeLight = false))
        // Paper quote card (dark icons) over an entry still on its field.
        assertFalse(StatusBarRule.resolve(listOf(true, false), themeLight = true))
    }

    @Test fun nothingLeftRestoresTheTheme() {
        assertEquals(false, StatusBarRule.resolve(emptyList(), themeLight = false))
        assertEquals(true, StatusBarRule.resolve(emptyList(), themeLight = true))
    }
}
