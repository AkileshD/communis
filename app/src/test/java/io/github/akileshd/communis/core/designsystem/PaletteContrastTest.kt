package io.github.akileshd.communis.core.designsystem

import androidx.compose.ui.graphics.toArgb
import io.github.akileshd.communis.core.designsystem.color.ColorMath
import io.github.akileshd.communis.core.designsystem.cover.CoverPalettes
import io.github.akileshd.communis.domain.model.DefaultCoverKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** DESIGN.md → Visual system: every text/background pair used meets WCAG AA (4.5:1) in both themes. */
class PaletteContrastTest {
    @Test
    fun everyTextPairMeetsAaInBothThemes() {
        val failures = listOf("dark" to DarkPalette, "light" to LightPalette).flatMap { (theme, palette) ->
            palette.textPairs().mapNotNull { (name, fg, bg) ->
                val ratio = ColorMath.contrast(fg.toArgb(), bg.toArgb())
                if (ratio < AA) "$theme $name = %.2f".format(ratio) else null
            }
        }
        assertTrue("Pairs under 4.5:1: $failures", failures.isEmpty())
    }

    /** DESIGN.md → Contrast: every text role on every surface, not only the pairs in use today (A4). */
    @Test
    fun everyTextRoleOnEverySurfaceMeetsAa() {
        val failures = listOf("dark" to DarkPalette, "light" to LightPalette).flatMap { (theme, p) ->
            val roles = listOf("ink" to p.ink, "reading" to p.reading, "muted" to p.muted, "faint" to p.faint, "accentText" to p.accentText, "error" to p.error)
            val surfaces = listOf("background" to p.background, "raised" to p.raised)
            roles.flatMap { (r, fg) ->
                surfaces.mapNotNull { (n, bg) ->
                    val ratio = ColorMath.contrast(fg.toArgb(), bg.toArgb())
                    if (ratio < AA) "$theme $r/$n = %.2f".format(ratio) else null
                }
            }
        }
        assertTrue("Pairs under 4.5:1: $failures", failures.isEmpty())
    }

    /** The switch's off thumb (Faint on Raised) is the one non-text mark that carries state on its own: ≥ 3:1. */
    @Test
    fun switchThumbOffMeetsNonTextContrast() {
        listOf(DarkPalette, LightPalette).forEach { p ->
            assertTrue(ColorMath.contrast(p.faint.toArgb(), p.raised.toArgb()) >= NON_TEXT)
            assertTrue(ColorMath.contrast(p.onAccent.toArgb(), p.accent.toArgb()) >= NON_TEXT)
        }
    }

    @Test
    fun ownerNumbersHold() {
        val night = DarkPalette.background.toArgb()
        assertEquals(17.7, ColorMath.contrast(DarkPalette.ink.toArgb(), night), 0.1)
        assertEquals(8.4, ColorMath.contrast(DarkPalette.muted.toArgb(), night), 0.1)
        assertEquals(5.4, ColorMath.contrast(DarkPalette.faint.toArgb(), night), 0.1)
        assertEquals(11.8, ColorMath.contrast(DarkPalette.accent.toArgb(), night), 0.1)
    }

    @Test
    fun fieldTextMeetsSevenToOneForEveryDefaultCover() {
        val ink = CommunisColors.FieldInk.toArgb()
        DefaultCoverKeys.ALL.forEach { key ->
            val field = ColorMath.fieldColor(CoverPalettes.forEntry(key, "x").deep.toArgb(), ink)
            assertTrue(key, ColorMath.contrast(ink, field) >= 7.0)
            val label = ColorMath.labelTint(field, ink)
            assertTrue("$key label", ColorMath.contrast(label, field) >= AA)
        }
    }

    @Test
    fun defaultCoverTitlesMeetAaOnTheirDeepStop() {
        DefaultCoverKeys.ALL.forEach { key ->
            val p = CoverPalettes.forEntry(key, "x")
            assertTrue(key, ColorMath.contrast(p.ink.toArgb(), p.deep.toArgb()) >= AA)
        }
    }

    private companion object {
        const val AA = 4.5
        const val NON_TEXT = 3.0
    }
}
