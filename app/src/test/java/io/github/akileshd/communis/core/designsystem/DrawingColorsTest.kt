package io.github.akileshd.communis.core.designsystem

import androidx.compose.ui.graphics.toArgb
import io.github.akileshd.communis.core.designsystem.color.ColorMath
import io.github.akileshd.communis.domain.model.DrawPage
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every drawing colour reads (≥ 3:1) on both blank pages, except Ink and Paper on their own (DECISIONS.md #143). */
class DrawingColorsTest {
    private fun contrast(index: Int, page: DrawPage) =
        ColorMath.contrast(DrawingColors.on(index, page).toArgb(), DrawingColors.background(page).toArgb())

    @Test fun coloursReadOnPaperAndNight() {
        DrawingColors.ALL.indices.forEach { i ->
            if (i != DrawingColors.PAPER) assertTrue("$i on Paper", contrast(i, DrawPage.Paper) >= 3.0)
            if (i != DrawingColors.INK) assertTrue("$i on Night", contrast(i, DrawPage.Night) >= 3.0)
        }
    }

    @Test fun aNewDrawingStartsWithAColourThatReads() {
        listOf(DrawPage.Paper, DrawPage.Night).forEach { assertTrue(contrast(DrawingColors.startFor(it), it) >= 7.0) }
    }
}
