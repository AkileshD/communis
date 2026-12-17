package io.github.akileshd.communis.core.designsystem.icon

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.akileshd.communis.core.designsystem.CommunisTheme

/**
 * The app's one icon set (DECISIONS.md #82, DESIGN.md → Icons): 24-unit viewport, 20-unit live
 * area, 1.5 stroke, square caps, miter joins, no fills (except the "more" dots). Drawn at 22 dp in
 * 48 dp targets and tinted by `Icon`. No Material icons anywhere.
 */
object CommunisIcons {
    val Home: ImageVector = lineIcon("Home", "M4 10.5 12 4l8 6.5V20h-5.5v-5.5h-5V20H4z")
    val Search: ImageVector = lineIcon("Search", circle(11f, 11f, 6.25f) + "M15.5 15.5l4.5 4.5")
    val Archive: ImageVector = lineIcon("Archive", "M3.75 4.75h16.5v4.5H3.75zM5.25 9.25v10h13.5v-10M10 13h4")
    val Profile: ImageVector = lineIcon("Profile", circle(12f, 8.5f, 3.75f) + "M4.75 20c.9-3.6 3.8-5.5 7.25-5.5s6.35 1.9 7.25 5.5")
    val Plus: ImageVector = lineIcon("Plus", PLUS)

    /** The (+) create button's plus: heavier stroke. */
    val PlusBold: ImageVector = lineIcon("PlusBold", PLUS, stroke = BOLD_STROKE)
    val Back: ImageVector = lineIcon("Back", "M15 5l-7 7 7 7")
    val Pin: ImageVector = lineIcon("Pin", "M9 4h6l-1 5 3 3v1.5H7V12l3-3zM12 13.5V20")
    val More: ImageVector = ImageVector.Builder("More", SIZE.dp, SIZE.dp, SIZE, SIZE).apply {
        addPath(
            pathData = addPathNodes(circle(6f, 12f, DOT) + circle(12f, 12f, DOT) + circle(18f, 12f, DOT)),
            fill = SolidColor(Color.Black),
        )
    }.build()
    val Pencil: ImageVector = lineIcon("Pencil", "M4 20h4L19 9l-4-4L4 16zM13 7l4 4")
    val Calendar: ImageVector = lineIcon("Calendar", "M4.75 6.25h14.5v13H4.75zM4.75 10.25h14.5M8.5 4v3.5M15.5 4v3.5")

    /** Added in the same style for the editor and See all (DECISIONS.md #82). */
    val Close: ImageVector = lineIcon("Close", "M6 6l12 12M18 6 6 18")
    val Arrow: ImageVector = lineIcon("Arrow", "M5 12h14M13 6l6 6-6 6")

    /** Phase 3 additions in the same style: folder picker tick, folder, delete. */
    val Check: ImageVector = lineIcon("Check", "M5 12.5l4.5 4.5L19 7.5")
    val Folder: ImageVector = lineIcon("Folder", "M3.75 5.75h6l2 2.5h8.5v10H3.75z")
    /** Home header light/dark switch: shows the theme you'd switch to. */
    val Sun: ImageVector = lineIcon(
        "Sun",
        circle(12f, 12f, 4f) + "M12 2.75v2M12 19.25v2M2.75 12h2M19.25 12h2M5.46 5.46l1.42 1.42M17.12 17.12l1.42 1.42M5.46 18.54l1.42-1.42M17.12 6.88l1.42-1.42",
    )
    val Moon: ImageVector = lineIcon("Moon", "M20 14.5A8 8 0 1 1 9.5 4a7.5 7.5 0 0 0 10.5 10.5z")
    val Trash: ImageVector = lineIcon("Trash", "M4.75 7h14.5M9.5 7V4.75h5V7M6.25 7l1 12.25h9.5l1-12.25M10.25 10.5v5.5M13.75 10.5v5.5")

    /** Round 1 voice notes, same line style (DESIGN.md → Icons). Play and Pause are outlines. */
    val Mic: ImageVector = lineIcon("Mic", "M9.25 6.75a2.75 2.75 0 0 1 5.5 0v4.5a2.75 2.75 0 0 1-5.5 0zM6 11.25a6 6 0 0 0 12 0M12 17.25v3M9 20.25h6")
    val Play: ImageVector = lineIcon("Play", "M8 5.25v13.5L18.5 12z")
    val Pause: ImageVector = lineIcon("Pause", "M7.25 5.25h3v13.5h-3zM13.75 5.25h3v13.5h-3z")
    val Marker: ImageVector = lineIcon("Marker", "M7 20.25V3.75M7 4.75h10.5l-2.5 3.5 2.5 3.5H7")

    /** Round 2 images and drawing (DECISIONS.md #136–#143), same line style. */
    val Image: ImageVector = lineIcon("Image", "M3.75 5.75h16.5v12.5H3.75zM3.75 15.5l4.5-4.5 4 4 2.5-2.5 5.5 5.5" + circle(15.5f, 9.25f, 1.5f))
    val Camera: ImageVector = lineIcon("Camera", "M3.75 7.75h4l1.5-2.5h5.5l1.5 2.5h4v11H3.75z" + circle(12f, 13f, 3.25f))
    val Brush: ImageVector = lineIcon("Brush", "M20 4l-9 9M11 13c-1.5-1.5-4-1-4.5 1.25-.3 1.5-.9 2.75-2.75 3.5 3 1 6.5.5 7.75-1.75.5-1 .25-2.25-.5-3z")
    val Eraser: ImageVector = lineIcon("Eraser", "M9 19.25h10.5M4.5 14.5l9-9 6 6-7.75 7.75H9.25zM9 10l6 6")
    val Undo: ImageVector = lineIcon("Undo", "M9 6 4.75 10.25 9 14.5M4.75 10.25h9.75a4.75 4.75 0 0 1 0 9.5H11")
    val Redo: ImageVector = lineIcon("Redo", "M15 6l4.25 4.25L15 14.5M19.25 10.25H9.5a4.75 4.75 0 0 0 0 9.5H13")

    /** Entry view → More → Quote card (#144). */
    val Quote: ImageVector = lineIcon("Quote", "M4.75 6.25h5.5v6c0 2.75-1.75 4.75-4.5 5.5M13.75 6.25h5.5v6c0 2.75-1.75 4.75-4.5 5.5M4.75 6.25v5.5h5.5M13.75 6.25v5.5h5.5")

    /** Archive → Looking back (#156): a wall of covers, shuffle, two side by side; and the letter (#160). */
    val Grid: ImageVector = lineIcon("Grid", "M4.75 4.75h6v6h-6zM13.25 4.75h6v6h-6zM4.75 13.25h6v6h-6zM13.25 13.25h6v6h-6z")
    val Shuffle: ImageVector = lineIcon("Shuffle", "M4 7.5h3.5l9 9H20M4 16.5h3.5l2.5-2.5M14 10l2.5-2.5H20M17.5 5 20 7.5 17.5 10M17.5 14l2.5 2.5-2.5 2.5")
    val ThenNow: ImageVector = lineIcon("ThenNow", "M4.75 5.75h5.5v12.5h-5.5zM13.75 5.75h5.5v12.5h-5.5z")
    val Letter: ImageVector = lineIcon("Letter", "M3.75 6.25h16.5v11.5H3.75zM3.75 6.75 12 13l8.25-6.25")

    /** Entry view → More → Save as PDF (#161). */
    val Page: ImageVector = lineIcon("Page", "M6 3.75h8l4 4v12.5H6zM13.75 4v4h4M9 12.25h6M9 15.75h6")

    // --- Round 4: the Details row (#166–#172) ---

    /** The Details row: three short lines with a dot before each, a list of small marks. */
    val Details: ImageVector = lineIcon("Details", "M9.5 7h10M9.5 12h10M9.5 17h10M4.75 6.25h1.5v1.5h-1.5zM4.75 11.25h1.5v1.5h-1.5zM4.75 16.25h1.5v1.5h-1.5z")

    /** A stamp: a tag with a punched hole, drawn small before fixed stamp words. */
    val Stamp: ImageVector = lineIcon("Stamp", "M4.25 4.25h7.5l8 8-7.5 7.5-8-8z" + circle(8.5f, 8.5f, 1.25f))

    /** Linked entries / threads (#167): two chain links. */
    val Link: ImageVector = lineIcon("Link", "M10.5 13.5l3-3M9 10.5l-3 3a2.75 2.75 0 0 0 3.9 3.9l3-3M15 13.5l3-3a2.75 2.75 0 0 0-3.9-3.9l-3 3")

    /** Favourite moment (#168): a clock face with its hands. */
    val Moment: ImageVector = lineIcon("Moment", circle(12f, 12f, 8.25f) + "M12 7.5V12l3 2")

    /** Comfort pile (#171): a stack of three soft layers. */
    val Comfort: ImageVector = lineIcon("Comfort", "M4.25 9.5 12 5.25l7.75 4.25L12 13.75zM4.25 13.75 12 18l7.75-4.25M4.25 17 12 21.25 19.75 17")

    /** Again (#169): a circular arrow. */
    val Again: ImageVector = lineIcon("Again", "M19.25 12a7.25 7.25 0 1 1-2.1-5.1M17.5 3.75v3.5H14")

    /** Diary (#234): a bound book with a ribbon. */
    val Diary: ImageVector = lineIcon("Diary", "M5.25 3.75h13.5v16.5H5.25zM8.25 3.75v16.5M12 3.75v6l1.75-1.5 1.75 1.5v-6")

    /** First time (#234): a small flag. */
    val First: ImageVector = lineIcon("First", "M6 20.25V4M6 4.75h11.5l-2.5 3.75 2.5 3.75H6")

    /** Unfinished (#234): a broken ring, a gap left open. */
    val Unfinished: ImageVector = lineIcon("Unfinished", "M12 3.75a8.25 8.25 0 1 1-7.15 4.13M12 9v6")

    internal val all: List<ImageVector>
        get() = listOf(Home, Search, Archive, Profile, Plus, Back, Pin, More, Pencil, Calendar, Close, Arrow, Check, Folder, Trash, Sun, Moon, Mic, Play, Pause, Marker, Image, Camera, Brush, Eraser, Undo, Redo, Quote, Grid, Shuffle, ThenNow, Letter, Page, Details, Stamp, Link, Moment, Comfort, Again, Diary, First, Unfinished)

    private fun lineIcon(name: String, path: String, stroke: Float = STROKE): ImageVector =
        ImageVector.Builder(name, SIZE.dp, SIZE.dp, SIZE, SIZE).apply {
            addPath(
                pathData = addPathNodes(path),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Square,
                strokeLineJoin = StrokeJoin.Miter,
                strokeLineMiter = MITER_LIMIT,
            )
        }.build()

    /** A closed circle as two arcs, starting at its right edge. */
    private fun circle(cx: Float, cy: Float, r: Float): String =
        "M${cx + r} ${cy}a$r $r 0 1 1 ${-2 * r} 0a$r $r 0 1 1 ${2 * r} 0z"

    private const val SIZE = 24f
    private const val STROKE = 1.5f
    private const val BOLD_STROKE = 2.25f
    private const val DOT = 1.5f
    private const val MITER_LIMIT = 4f
    private const val PLUS = "M12 5v14M5 12h14"
}

@Preview(showBackground = true)
@Composable
private fun CommunisIconsPreview() {
    CommunisTheme {
        Row(Modifier.padding(CommunisTheme.spacing.xs)) {
            CommunisIcons.all.forEach { icon ->
                Box(Modifier.size(CommunisTheme.sizes.touchTarget), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = CommunisTheme.palette.ink, modifier = Modifier.size(CommunisTheme.sizes.icon))
                }
            }
        }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CommunisIconsDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Row(Modifier.padding(CommunisTheme.spacing.xs)) {
            CommunisIcons.all.forEach { icon ->
                Box(Modifier.size(CommunisTheme.sizes.touchTarget), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = CommunisTheme.palette.ink, modifier = Modifier.size(CommunisTheme.sizes.icon))
                }
            }
        }
    }
}
