package io.github.akileshd.communis.core.designsystem.cover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import java.io.File
import kotlin.math.floor
import kotlin.math.max

/** What a cover shows. Built by core/storage from an entry; drawn by [EntryCover]. */
@Immutable
sealed interface CoverUi {
    /** Palette for the default cover and for surrounds; always present. */
    val palette: CoverPalette

    /** Display title, or null for "Untitled". */
    val title: String?

    data class Image(val file: File, val accent: Color?, override val palette: CoverPalette, override val title: String?) : CoverUi

    data class Default(override val palette: CoverPalette, override val title: String?) : CoverUi
}

/** How much title type a default cover carries at a given size. */
enum class CoverTitle { Large, Medium, Initial, None }

/** An entry's cover: the stored image (cropped to fill), or the designed default cover. */
@Composable
fun EntryCover(
    cover: CoverUi,
    titleSize: CoverTitle,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    when (cover) {
        is CoverUi.Default -> DefaultCover(cover.palette, cover.title, titleSize, modifier)
        is CoverUi.Image -> {
            var failed by remember(cover.file) { mutableStateOf(false) }
            if (failed) {
                DefaultCover(cover.palette, cover.title, titleSize, modifier)
            } else {
                Box(modifier.background(CommunisTheme.palette.raised)) {
                    AsyncImage(
                        model = cover.file,
                        contentDescription = null,
                        contentScale = contentScale,
                        onState = { if (it is AsyncImagePainter.State.Error) failed = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

/**
 * Default cover (DECISIONS.md #63): a multi-stop diagonal gradient from the palette, a soft light
 * bloom in the top corner, film grain, and the title set in the display serif.
 */
@Composable
fun DefaultCover(
    palette: CoverPalette,
    title: String?,
    titleSize: CoverTitle,
    modifier: Modifier = Modifier,
) {
    val text = title ?: stringResource(R.string.entry_untitled)
    // Grain has a fixed pixel size, so it is fainter on small covers where it would read as static.
    val grain = if (titleSize == CoverTitle.Large || titleSize == CoverTitle.Medium) Grain.STRENGTH_LARGE else Grain.STRENGTH_SMALL
    Box(
        modifier = modifier.drawWithCache {
            val diagonal = Brush.linearGradient(
                0f to palette.light,
                0.45f to palette.mid,
                1f to palette.deep,
                start = Offset(size.width, 0f),
                end = Offset(0f, size.height),
            )
            val bloom = Brush.radialGradient(
                colors = listOf(palette.light.copy(alpha = 0.55f), Color.Transparent),
                center = Offset(size.width * 0.85f, size.height * 0.1f),
                radius = max(size.width, size.height) * 0.7f,
            )
            onDrawBehind {
                drawRect(diagonal)
                drawRect(bloom)
                drawRect(Grain.brush, alpha = grain)
            }
        },
    ) {
        val style = when (titleSize) {
            CoverTitle.Large -> CommunisTheme.type.coverTitle
            CoverTitle.Medium -> CommunisTheme.type.coverTitleSmall
            CoverTitle.Initial -> CommunisTheme.type.coverInitial
            CoverTitle.None -> null
        }
        if (style != null && titleSize == CoverTitle.Initial) {
            Text(
                text = text.trim().take(1),
                style = style,
                color = palette.ink,
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center).padding(CommunisTheme.spacing.xxs),
            )
        } else if (style != null) {
            BoxWithConstraints(Modifier.align(Alignment.BottomStart).padding(CommunisTheme.spacing.md)) {
                val measurer = rememberTextMeasurer()
                val width = constraints.maxWidth
                // Large font sizes would break a long word across lines in a small cover: shrink the title until its
                // longest word fits on a line (Phase 6, A4), as the quote card steps down to fit (#152).
                val density = LocalDensity.current
                val fitted = remember(text, style, width, measurer, density) {
                    val words = text.split(' ', '\n').filter { it.isNotEmpty() }
                    fun widest(st: TextStyle) = words.maxOfOrNull { measurer.measure(it, st, maxLines = 1, softWrap = false).size.width } ?: 0
                    // Scale in pixels: with Android's non-linear font scaling, scaling the sp value shrinks big text less.
                    fun scaled(f: Float) = with(density) {
                        style.copy(fontSize = (style.fontSize.toPx() * f).toSp(), lineHeight = (style.lineHeight.toPx() * f).toSp())
                    }
                    var scale = CoverTitleFit.scale(widest(style), width)
                    var result = if (scale == 1f) style else scaled(scale)
                    while (scale > CoverTitleFit.MIN && widest(result) > width) {
                        scale = (scale - CoverTitleFit.STEP).coerceAtLeast(CoverTitleFit.MIN)
                        result = scaled(scale)
                    }
                    result
                }
                Text(
                    text = text,
                    style = fitted,
                    color = palette.ink,
                    maxLines = if (titleSize == CoverTitle.Large) 4 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Preview
@Composable
private fun DefaultCoverPreview() {
    CommunisTheme {
        DefaultCover(
            palette = CoverPalettes.forEntry("dusk", "x"),
            title = "In the Mood for Love",
            titleSize = CoverTitle.Large,
            modifier = Modifier.size(CommunisTheme.sizes.recentCoverWidth, CommunisTheme.sizes.recentCoverHeight),
        )
    }
}

/** How far a default-cover title shrinks so its widest word fits on one line. */
internal object CoverTitleFit {
    /** Never below a third: past that the cover is too small for a title anyway, and the word breaks as before. The full title is also under every small cover. */
    const val MIN = 0.33f

    /** Scale for a title whose widest word is [widest] px in a column [available] px wide, in 2% steps, rounded down. */
    fun scale(widest: Int, available: Int): Float {
        if (widest <= available || widest <= 0) return 1f
        val exact = available.toFloat() / widest
        return maxOf(MIN, floor(exact * STEPS_PER_UNIT) / STEPS_PER_UNIT)
    }

    /** Further step if rounding still leaves the widest word a pixel too wide. */
    const val STEP = 0.02f

    private const val STEPS_PER_UNIT = 50f
}
