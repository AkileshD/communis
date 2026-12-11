package io.github.akileshd.communis.core.designsystem.cover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import java.io.File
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
        if (style != null) {
            val shown = if (titleSize == CoverTitle.Initial) text.trim().take(1) else text
            Text(
                text = shown,
                style = style,
                color = palette.ink,
                maxLines = if (titleSize == CoverTitle.Large) 4 else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(if (titleSize == CoverTitle.Initial) Alignment.Center else Alignment.BottomStart)
                    .padding(if (titleSize == CoverTitle.Initial) CommunisTheme.spacing.xxs else CommunisTheme.spacing.md),
            )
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
