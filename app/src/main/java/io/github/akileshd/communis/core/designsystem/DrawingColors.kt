package io.github.akileshd.communis.core.designsystem

import androidx.compose.ui.graphics.Color
import io.github.akileshd.communis.R
import io.github.akileshd.communis.domain.model.DrawLimits
import io.github.akileshd.communis.domain.model.DrawPage

/**
 * The drawing colours (DECISIONS.md #143, #150). Strokes store an **index** into [ALL]: never reorder or
 * remove one. Rust, Sea, Moss and Plum are the cover palettes' hues at a lightness that reads on both
 * pages (≥ 3:1 on Paper and on Night, unit-tested). Marigold is too light for Paper, so a Paper page
 * uses a deeper one. Ink and Paper are for each other's page, and both for photos.
 */
object DrawingColors {
    val Paper = Color(0xFFF6F5F2)
    val Night = CommunisColors.Night

    data class Swatch(val color: Color, val onPaper: Color, val label: Int)

    const val INK = 0
    const val PAPER = 1
    const val MARIGOLD = 2

    val ALL: List<Swatch> = listOf(
        swatch(Night, R.string.drawing_colour_ink),
        swatch(Paper, R.string.drawing_colour_paper),
        Swatch(Color(0xFFF4C34F), onPaper = Color(0xFFB07D00), R.string.drawing_colour_marigold),
        swatch(Color(0xFFC8603A), R.string.drawing_colour_rust),
        swatch(Color(0xFF3A8A9E), R.string.drawing_colour_sea),
        swatch(Color(0xFF6B8F5A), R.string.drawing_colour_moss),
        swatch(Color(0xFFA85C86), R.string.drawing_colour_plum),
    ).also { check(it.size == DrawLimits.COLORS) { "drawing colours out of sync with DrawLimits.COLORS" } }

    /** Colour [index] as drawn on [page]. */
    fun on(index: Int, page: DrawPage): Color = ALL[index].let { if (page == DrawPage.Paper) it.onPaper else it.color }

    /** A blank page's own colour; a photo page has none. */
    fun background(page: DrawPage): Color = if (page == DrawPage.Paper) Paper else Night

    /** The colour a new drawing starts with: one that reads on its page. */
    fun startFor(page: DrawPage): Int = when (page) {
        DrawPage.Paper -> INK
        DrawPage.Night -> PAPER
        DrawPage.Image -> MARIGOLD
    }

    private fun swatch(c: Color, label: Int) = Swatch(c, c, label)
}
