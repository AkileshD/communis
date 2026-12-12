package io.github.akileshd.communis.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.domain.model.ImageLayout
import io.github.akileshd.communis.domain.text.ScrapTilt
import io.github.akileshd.communis.domain.text.WrapSplit
import java.io.File

/**
 * One inline picture as the UI draws it (DECISIONS.md #136–#137): [tokenId] is the body token's id
 * (an image or a drawing), [file] what to show (a drawing's render), [aspect] width / height.
 */
@Immutable
data class InlineImageUi(
    val tokenId: String,
    val file: File,
    val aspect: Float,
    val caption: String?,
    val drawing: Boolean = false,
    /** A drawing over a photo: "Remove drawing" can bring the photo back (#142). */
    val hasBase: Boolean = false,
)

/**
 * Inline image layouts, promoted from the owner-approved mockups A–F (#135): [InlineImageBlock]
 * (full, inset, scrapbook, a wrap with nothing to wrap), [ImageGroup] (pair / strip) and
 * [WrapParagraph] (a picture with the next paragraph flowing beside it). Used by the entry view and,
 * as a live preview, by the editor. [bleed] is the reading column's side padding: Full breaks out of
 * it to the screen edges. [selected] draws the editor's Marigold outline.
 */
@Composable
fun InlineImageBlock(
    image: InlineImageUi,
    layout: ImageLayout,
    bleed: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    val spacing = CommunisTheme.spacing
    val sizes = CommunisTheme.sizes
    val shape = CommunisTheme.shapeTokens.coverSmall
    Column(modifier.fillMaxWidth().padding(vertical = spacing.xs)) {
        when (layout) {
            ImageLayout.Full -> {
                Picture(image, RectangleShape, selected, onClick, Modifier.breakOut(bleed).fillMaxWidth())
                image.caption?.let { CaptionLine(it) }
            }
            ImageLayout.Inset, ImageLayout.Pair, ImageLayout.Auto -> {
                val stacked = LocalDensity.current.fontScale >= sizes.chipWrapFontScale
                if (stacked || image.caption == null) {
                    Picture(image, shape, selected, onClick, Modifier.fillMaxWidth(sizes.inlineInsetFraction))
                    image.caption?.let { CaptionLine(it) }
                } else {
                    // A margin note beside the picture (mockup D).
                    Row(verticalAlignment = Alignment.Bottom) {
                        Picture(image, shape, selected, onClick, Modifier.fillMaxWidth(sizes.inlineInsetFraction))
                        Spacer(Modifier.width(spacing.md))
                        Column(Modifier.weight(1f)) {
                            Tick()
                            Spacer(Modifier.height(spacing.xs))
                            Caption(image.caption)
                        }
                    }
                }
            }
            ImageLayout.WrapLeft, ImageLayout.WrapRight -> {
                val align = if (layout == ImageLayout.WrapLeft) Alignment.Start else Alignment.End
                Column(Modifier.fillMaxWidth(), horizontalAlignment = align) {
                    Picture(image, shape, selected, onClick, Modifier.fillMaxWidth(sizes.inlineWrapFraction))
                    image.caption?.let { CaptionLine(it) }
                }
            }
            ImageLayout.Scrap -> Box(Modifier.fillMaxWidth().padding(vertical = spacing.sm), contentAlignment = Alignment.Center) {
                Print(image, selected, onClick, Modifier.fillMaxWidth(sizes.inlinePrintFraction))
            }
        }
    }
}

/** 2–3 pictures side by side at one height; widths follow their shapes (mockup B). One caption line. */
@Composable
fun ImageGroup(
    images: List<InlineImageUi>,
    onClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    selectedId: String? = null,
) {
    val spacing = CommunisTheme.spacing
    val shape = CommunisTheme.shapeTokens.coverSmall
    Column(modifier.fillMaxWidth().padding(vertical = spacing.xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.thumbGap)) {
            images.forEach { img ->
                Picture(img, shape, img.tokenId == selectedId, { onClick(img.tokenId) }, Modifier.weight(img.aspect))
            }
        }
        val captions = images.mapNotNull { it.caption }
        if (captions.isNotEmpty()) CaptionLine(captions.joinToString(stringResource(R.string.caption_join)))
    }
}

/**
 * A portrait picture at 45% of the column on one side, the paragraph measured with a text measurer
 * and split after the last line that ends above the picture's bottom; the rest runs full width
 * below (mockup C). Under [WrapSplit.MIN_CHARS_PER_LINE] characters a line (large text), the picture
 * sits above the text instead.
 */
@Composable
fun WrapParagraph(
    image: InlineImageUi,
    right: Boolean,
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = CommunisTheme.spacing
    val sizes = CommunisTheme.sizes
    val shape = CommunisTheme.shapeTokens.coverSmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth().padding(vertical = spacing.xs)) {
        val full = maxWidth
        val imageWidth = full * sizes.inlineWrapFraction
        val narrow = full - imageWidth - spacing.md
        val imageHeightPx = with(density) { (imageWidth / image.aspect.coerceIn(MIN_ASPECT, MAX_ASPECT)).toPx() }
        val split = remember(text, style, narrow, density, imageHeightPx) {
            val layout = measurer.measure(text, style, constraints = Constraints(maxWidth = with(density) { narrow.roundToPx().coerceAtLeast(1) }))
            WrapSplit.split(
                lineEnds = (0 until layout.lineCount).map { layout.getLineEnd(it, visibleEnd = false) },
                lineBottoms = (0 until layout.lineCount).map { layout.getLineBottom(it) },
                imageHeight = imageHeightPx,
            )
        }
        if (split == null) {
            Column {
                Picture(image, shape, false, onClick, Modifier.width(full * sizes.inlineInsetFraction))
                image.caption?.let { CaptionLine(it) }
                Spacer(Modifier.height(spacing.xs))
                Text(text, style = style, color = color)
            }
        } else {
            Column {
                Row {
                    val beside: @Composable () -> Unit = {
                        Text(text.subSequence(0, split).trimEndAnnotated(), style = style, color = color, modifier = Modifier.width(narrow))
                    }
                    if (right) beside()
                    if (right) Spacer(Modifier.width(spacing.md))
                    Column(Modifier.width(imageWidth)) {
                        Picture(image, shape, false, onClick, Modifier.fillMaxWidth())
                        image.caption?.let { Caption(it, Modifier.padding(top = spacing.xs)) }
                    }
                    if (!right) Spacer(Modifier.width(spacing.md))
                    if (!right) beside()
                }
                val rest = text.subSequence(split, text.length).trimStartAnnotated()
                if (rest.isNotEmpty()) Text(rest, style = style, color = color)
            }
        }
    }
}

@Composable
private fun Picture(image: InlineImageUi, shape: Shape, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val palette = CommunisTheme.palette
    val label = image.caption ?: stringResource(if (image.drawing) R.string.inline_drawing_a11y else R.string.inline_image_a11y)
    val outline = if (selected) Modifier.border(BorderStroke(CommunisTheme.sizes.selectedOutline, palette.accent), shape) else Modifier
    AsyncImage(
        model = image.file,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .aspectRatio(image.aspect.coerceIn(MIN_ASPECT, MAX_ASPECT))
            .clip(shape)
            .background(palette.raised)
            .then(outline)
            .clickable(role = Role.Image, onClickLabel = stringResource(R.string.inline_image_open), onClick = onClick)
            .semantics { contentDescription = label },
    )
}

/** A print with a paper edge, turned a little (fixed per image, #137), soft shadow (mockup E). */
@Composable
private fun Print(image: InlineImageUi, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    val shape = CommunisTheme.shapeTokens.coverSmall
    val tilt = remember(image.tokenId) { ScrapTilt.degreesFor(image.tokenId) }
    Column(
        modifier
            .rotate(tilt)
            .shadow(CommunisTheme.elevation.raised, shape)
            .clip(shape)
            .background(palette.raised)
            .border(BorderStroke(CommunisTheme.sizes.hairline, palette.hairline), shape)
            .padding(spacing.xs),
    ) {
        Picture(image, RectangleShape, selected, onClick, Modifier.fillMaxWidth())
        image.caption?.let { Caption(it, Modifier.padding(top = spacing.xs, bottom = spacing.xxs)) }
    }
}

/** Captions: Meta in Faint, roman (no italics in the UI, #80). */
@Composable
private fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(text, style = CommunisTheme.type.meta, color = CommunisTheme.palette.faint, modifier = modifier)
}

/** A short Marigold tick that ties a caption to its picture (the tab tick's size). */
@Composable
private fun Tick() {
    val sizes = CommunisTheme.sizes
    Box(Modifier.size(sizes.tabTickWidth, sizes.tabTickHeight).background(CommunisTheme.palette.accent, CommunisTheme.shapeTokens.chip))
}

@Composable
private fun CaptionLine(text: String) {
    val spacing = CommunisTheme.spacing
    Row(Modifier.padding(top = spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Tick()
        Spacer(Modifier.width(spacing.xs))
        Caption(text)
    }
}

/** Widens the element by [bleed] on both sides, so it reaches past the column's padding. */
private fun Modifier.breakOut(bleed: Dp): Modifier = layout { measurable, constraints ->
    val extra = (bleed * 2).roundToPx()
    val width = if (constraints.hasBoundedWidth) constraints.maxWidth + extra else constraints.maxWidth
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}

private fun AnnotatedString.trimEndAnnotated(): AnnotatedString {
    var end = length
    while (end > 0 && text[end - 1].isWhitespace()) end--
    return subSequence(0, end)
}

private fun AnnotatedString.trimStartAnnotated(): AnnotatedString {
    var start = 0
    while (start < length && text[start].isWhitespace()) start++
    return subSequence(start, length)
}

/** Keeps extreme files (a 1×4000 strip) from producing unusable layouts. */
private const val MIN_ASPECT = 0.25f
private const val MAX_ASPECT = 4f
