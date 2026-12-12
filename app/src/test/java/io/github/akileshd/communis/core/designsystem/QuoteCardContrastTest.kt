package io.github.akileshd.communis.core.designsystem

import androidx.compose.ui.graphics.toArgb
import io.github.akileshd.communis.core.designsystem.color.ColorMath
import io.github.akileshd.communis.feature.entry.ui.EntryField
import org.junit.Assert.assertTrue
import org.junit.Test

/** The quote card reads on every variant (DECISIONS.md #144): ≥ 4.5:1 whatever the cover shows. */
class QuoteCardContrastTest {
    private val ink = CommunisColors.FieldInk.toArgb()
    private val night = CommunisColors.Night.toArgb()
    private val scrim = ColorMath.scrimAlpha(ink, night)

    /** Every 17th value per channel, 0 and 255 included: 4,096 picture colours. */
    private val pixels = (0..255 step 17).flatMap { r -> (0..255 step 17).flatMap { g -> (0..255 step 17).map { b -> 0xFF000000.toInt() or (r shl 16) or (g shl 8) or b } } }

    @Test fun textOnTheScrimReadsOverAnyPicture() {
        val worst = pixels.minOf { ColorMath.contrast(ink, ColorMath.over(night, scrim, it)) }
        assertTrue("worst $worst", worst >= 4.5)
    }

    @Test fun theScrimIsNoDarkerThanItNeedsToBe() {
        assertTrue(ColorMath.contrast(ink, ColorMath.over(night, scrim - 0.01f, 0xFFFFFFFF.toInt())) < 4.5)
        assertTrue("the cover still shows through: $scrim", scrim in 0.4f..0.7f)
    }

    @Test fun textOnTheColourFieldReadsForAnyAccent() {
        pixels.filterIndexed { i, _ -> i % 7 == 0 }.forEach { accent ->
            val field = EntryField.from(androidx.compose.ui.graphics.Color(accent))
            assertTrue(ColorMath.contrast(ink, field.color.toArgb()) >= 4.5)
            assertTrue(ColorMath.contrast(field.label.toArgb(), field.color.toArgb()) >= 4.5)
        }
    }

    @Test fun textOnPaperReads() {
        val paper = LightPalette.background.toArgb()
        assertTrue(ColorMath.contrast(LightPalette.ink.toArgb(), paper) >= 4.5)
        assertTrue(ColorMath.contrast(LightPalette.muted.toArgb(), paper) >= 4.5)
    }
}
