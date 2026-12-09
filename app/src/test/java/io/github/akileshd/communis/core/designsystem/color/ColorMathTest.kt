package io.github.akileshd.communis.core.designsystem.color

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorMathTest {
    private val ink = 0xFFF2F4F7.toInt()

    @Test
    fun contrastMatchesWcagReferences() {
        assertEquals(21.0, ColorMath.contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
        assertEquals(1.0, ColorMath.contrast(0xFF777777.toInt(), 0xFF777777.toInt()), 0.0001)
        assertEquals(4.48, ColorMath.contrast(0xFF777777.toInt(), 0xFFFFFFFF.toInt()), 0.01)
    }

    @Test
    fun oklchRoundTripsSrgb() {
        listOf(0xFFF4C34F, 0xFF2F6676, 0xFF0B0D10, 0xFFB4532F, 0xFF7C3B5E, 0xFFFFFFFF).forEach { c ->
            val argb = c.toInt()
            assertEquals(Integer.toHexString(argb), argb, ColorMath.fromOklch(ColorMath.toOklch(argb)))
        }
    }

    @Test
    fun fieldReachesSevenToOneAndKeepsHue() {
        // Light, saturated accents: sky blue, sunset orange, pale green, marigold, pink.
        listOf(0xFF9CC3E0, 0xFFE38B4A, 0xFFB9C29A, 0xFFF4C34F, 0xFFDDAABB).forEach { c ->
            val accent = c.toInt()
            val field = ColorMath.fieldColor(accent, ink)
            assertTrue(Integer.toHexString(accent), ColorMath.contrast(ink, field) >= 7.0)
            val before = ColorMath.toOklch(accent)
            val after = ColorMath.toOklch(field)
            assertTrue("darker", after.l < before.l)
            assertTrue("hue kept for ${Integer.toHexString(accent)}", ColorMath.hueDistance(before.h, after.h) < HUE_TOLERANCE)
            assertTrue("not darker than needed", after.l > before.l * 0.2)
        }
    }

    @Test
    fun fieldStopsAsSoonAsItPasses() {
        val field = ColorMath.fieldColor(0xFF6E8FB0.toInt(), ink)
        val ratio = ColorMath.contrast(ink, field)
        assertTrue(ratio >= 7.0)
        assertTrue("barely over, not crushed to black: $ratio", ratio < 7.6)
    }

    @Test
    fun alreadyDarkAccentIsUnchanged() {
        val dark = 0xFF1F1A33.toInt()
        assertEquals(dark, ColorMath.fieldColor(dark, ink))
    }

    @Test
    fun greyAccentStaysGrey() {
        val field = ColorMath.toOklch(ColorMath.fieldColor(0xFF9A9A9A.toInt(), ink))
        assertTrue(field.c < 0.01)
    }

    @Test
    fun labelTintIsLighterThanFieldAndReadable() {
        val field = ColorMath.fieldColor(0xFF9CC3E0.toInt(), ink)
        val label = ColorMath.labelTint(field, ink)
        assertTrue(ColorMath.contrast(label, field) >= 4.5)
        assertTrue(ColorMath.luminance(label) < ColorMath.luminance(ink))
        assertTrue(ColorMath.luminance(label) > ColorMath.luminance(field))
    }

    private companion object {
        const val HUE_TOLERANCE = 0.08
    }
}
