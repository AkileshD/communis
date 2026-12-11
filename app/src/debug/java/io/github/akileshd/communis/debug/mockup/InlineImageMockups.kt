package io.github.akileshd.communis.debug.mockup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.R

/** The six layouts on the owner's list (DECISIONS.md #127), plus the editor frame for F. */
internal enum class MockupPage(val label: Int) {
    A(R.string.mockup_a), B(R.string.mockup_b), C(R.string.mockup_c), D(R.string.mockup_d),
    E(R.string.mockup_e), F(R.string.mockup_f), FEditor(R.string.mockup_f_editor),
}

/** Layout proportions for the mockups (fractions and angles, not sizes). */
private object Mock {
    const val WRAP_WIDTH = 0.45f
    const val INSET_WIDTH = 0.62f
    const val PRINT_WIDTH = 0.58f
    const val PRINT_TILT_LEFT = -2.5f
    const val PRINT_TILT_RIGHT = 2f
    const val PRINT_OVERLAP_X = 0.36f
    const val PRINT_OVERLAP_Y = 0.42f

    /** Below this many characters per line beside a wrapped image, the text would read as a column of fragments. */
    const val MIN_WRAP_CHARS_PER_LINE = 16
}

internal class SampleSet(
    val coast: SampleImage,
    val lighthouse: SampleImage,
    val lavender: SampleImage,
    val bench: SampleImage,
    val path: SampleImage,
)

@Composable
internal fun rememberSamples(): SampleSet = remember {
    SampleSet(SampleImages.coast(), SampleImages.lighthouse(), SampleImages.lavender(), SampleImages.bench(), SampleImages.path())
}

@Composable
internal fun MockupScreen(page: MockupPage, dark: Boolean, onPage: (MockupPage) -> Unit, onToggleTheme: () -> Unit) {
    val samples = rememberSamples()
    Surface(color = CommunisTheme.palette.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            PageChips(page, dark, onPage, onToggleTheme)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = CommunisTheme.sizes.readingColumnMax).fillMaxWidth().padding(bottom = CommunisTheme.spacing.xxl)) {
                    when (page) {
                        MockupPage.A -> FullBleed(samples)
                        MockupPage.B -> Pairs(samples)
                        MockupPage.C -> Wrap(samples)
                        MockupPage.D -> Inset(samples)
                        MockupPage.E -> Scrapbook(samples)
                        MockupPage.F -> AutoRhythm(samples)
                        MockupPage.FEditor -> AutoEditor(samples)
                    }
                }
            }
        }
    }
}

@Composable
private fun PageChips(page: MockupPage, dark: Boolean, onPage: (MockupPage) -> Unit, onToggleTheme: () -> Unit) {
    val spacing = CommunisTheme.spacing
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = spacing.gutter, vertical = spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        MockupPage.entries.forEach { p -> Chip(stringResource(p.label), p == page) { onPage(p) } }
        Chip(stringResource(if (dark) R.string.mockup_theme_light else R.string.mockup_theme_dark), false, onToggleTheme)
    }
}

/** The app's filter-chip treatment: hairline stroke; active = Marigold stroke and text (DESIGN.md → Search). */
@Composable
private fun Chip(text: String, active: Boolean, onClick: () -> Unit) {
    val palette = CommunisTheme.palette
    val shape = CommunisTheme.shapeTokens.chip
    Box(
        Modifier
            .heightIn(min = CommunisTheme.sizes.touchTarget)
            .clip(shape)
            .border(BorderStroke(CommunisTheme.sizes.hairline, if (active) palette.accent else palette.chipStroke), shape)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = active }
            .padding(horizontal = CommunisTheme.spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = CommunisTheme.type.chipTitle, color = if (active) palette.accentText else palette.muted)
    }
}

// --- The entry view pieces, in its real styles (EntryScreen → Body) ---

@Composable
private fun Side(content: @Composable () -> Unit) {
    val s = CommunisTheme.spacing
    Box(Modifier.fillMaxWidth().padding(horizontal = s.lg)) { content() }
}

@Composable
private fun Header() {
    val palette = CommunisTheme.palette
    val spacing = CommunisTheme.spacing
    Side {
        Column(Modifier.padding(top = spacing.lg)) {
            Text(stringResource(R.string.mockup_date), style = CommunisTheme.type.entryDate, color = palette.accentText)
            Spacer(Modifier.height(spacing.xs))
            Text(stringResource(R.string.mockup_title), style = CommunisTheme.type.entryTitle, color = palette.ink, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(spacing.xs))
            Text(stringResource(R.string.mockup_meta), style = CommunisTheme.type.metaLarge, color = palette.faint)
            Spacer(Modifier.height(spacing.md))
            HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = palette.hairline)
            Spacer(Modifier.height(spacing.lg))
        }
    }
}

@Composable
private fun Para(res: Int) {
    Side {
        Text(stringResource(res), style = CommunisTheme.type.body, color = CommunisTheme.palette.reading, modifier = Modifier.padding(bottom = CommunisTheme.spacing.md))
    }
}

@Composable
private fun Picture(image: SampleImage, modifier: Modifier = Modifier) {
    Image(
        bitmap = image.bitmap,
        contentDescription = stringResource(R.string.mockup_image_a11y),
        contentScale = ContentScale.Crop,
        modifier = modifier.aspectRatio(image.aspect),
    )
}

@Composable
private fun Caption(res: Int, modifier: Modifier = Modifier) {
    Text(stringResource(res), style = CommunisTheme.type.meta.copy(fontStyle = FontStyle.Italic), color = CommunisTheme.palette.faint, modifier = modifier)
}

/** A short Marigold tick that ties a caption to its picture (the tab tick's size). */
@Composable
private fun Tick() {
    val sizes = CommunisTheme.sizes
    Box(Modifier.size(sizes.tabTickWidth, sizes.tabTickHeight).clip(CommunisTheme.shapeTokens.chip).border(BorderStroke(sizes.tabTickHeight, CommunisTheme.palette.accent)))
}

@Composable
private fun CaptionWithTick(res: Int) {
    val spacing = CommunisTheme.spacing
    Side {
        Row(Modifier.padding(top = spacing.xs, bottom = spacing.lg), verticalAlignment = Alignment.CenterVertically) {
            Tick()
            Spacer(Modifier.width(spacing.xs))
            Caption(res)
        }
    }
}

/** Full width of the screen, no corners: the picture breaks out of the reading column. */
@Composable
private fun FullBleedImage(image: SampleImage, caption: Int) {
    Spacer(Modifier.height(CommunisTheme.spacing.xs))
    Picture(image, Modifier.fillMaxWidth())
    CaptionWithTick(caption)
}

/** Pictures side by side, all the same height: widths follow their shapes. */
@Composable
private fun ImageRow(images: List<SampleImage>, caption: Int) {
    val spacing = CommunisTheme.spacing
    val shape = CommunisTheme.shapeTokens.coverSmall
    Side {
        Column(Modifier.padding(top = spacing.xs)) {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.thumbGap)) {
                images.forEach { Picture(it, Modifier.weight(it.aspect).clip(shape)) }
            }
            Row(Modifier.padding(top = spacing.xs, bottom = spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                Tick()
                Spacer(Modifier.width(spacing.xs))
                Caption(caption)
            }
        }
    }
}

@Composable
private fun FullBleed(s: SampleSet) {
    Header()
    Para(R.string.mockup_p1)
    FullBleedImage(s.coast, R.string.mockup_caption_coast)
    Para(R.string.mockup_p2)
    Para(R.string.mockup_p3)
}

@Composable
private fun Pairs(s: SampleSet) {
    Header()
    Para(R.string.mockup_p1)
    ImageRow(listOf(s.lighthouse, s.lavender), R.string.mockup_caption_pair)
    Para(R.string.mockup_p2)
    ImageRow(listOf(s.path, s.bench, s.lighthouse), R.string.mockup_caption_strip)
    Para(R.string.mockup_p3)
}

/**
 * A portrait picture floated right at ~45% of the column; the text beside it is measured with
 * [rememberTextMeasurer] and split after the last line that ends above the picture's bottom, the
 * rest runs full width below. When the narrow column would fit fewer than
 * [Mock.MIN_WRAP_CHARS_PER_LINE] characters a line (large font sizes), it falls back to the
 * picture above the text.
 */
@Composable
private fun WrapBlock(image: SampleImage, text: String) {
    val spacing = CommunisTheme.spacing
    val style = CommunisTheme.type.body
    val color = CommunisTheme.palette.reading
    val shape = CommunisTheme.shapeTokens.coverSmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    Side {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val full = maxWidth
            val imageWidth: Dp = full * Mock.WRAP_WIDTH
            val narrow: Dp = full - imageWidth - spacing.md
            val imageHeightPx = with(density) { (imageWidth / image.aspect).toPx() }
            val layout = remember(text, style, narrow, density) {
                measurer.measure(text, style, constraints = Constraints(maxWidth = with(density) { narrow.roundToPx() }))
            }
            var lastBeside = -1
            for (i in 0 until layout.lineCount) if (layout.getLineBottom(i) <= imageHeightPx) lastBeside = i
            val split = if (lastBeside >= 0) layout.getLineEnd(lastBeside, visibleEnd = false) else 0
            val charsPerLine = if (lastBeside >= 0) split / (lastBeside + 1) else 0
            if (charsPerLine < Mock.MIN_WRAP_CHARS_PER_LINE) {
                Column {
                    Picture(image, Modifier.width(full * Mock.INSET_WIDTH).clip(shape))
                    Caption(R.string.mockup_wrap_fallback, Modifier.padding(top = spacing.xs, bottom = spacing.md))
                    Text(text, style = style, color = color, modifier = Modifier.padding(bottom = spacing.md))
                }
            } else {
                Column {
                    Row {
                        Text(text.substring(0, split).trimEnd(), style = style, color = color, modifier = Modifier.width(narrow))
                        Spacer(Modifier.width(spacing.md))
                        Picture(image, Modifier.width(imageWidth).clip(shape))
                    }
                    val rest = text.substring(split).trimStart()
                    if (rest.isNotEmpty()) Text(rest, style = style, color = color, modifier = Modifier.padding(bottom = spacing.md))
                }
            }
        }
    }
}

@Composable
private fun Wrap(s: SampleSet) {
    Header()
    Para(R.string.mockup_p1)
    WrapBlock(s.lighthouse, stringResource(R.string.mockup_p2) + "\n\n" + stringResource(R.string.mockup_p3))
}

/** A smaller picture on the left, a margin note beside it; at large text the note moves under it. */
@Composable
private fun InsetBlock(image: SampleImage, note: Int) {
    val spacing = CommunisTheme.spacing
    val shape = CommunisTheme.shapeTokens.coverSmall
    val stacked = LocalDensity.current.fontScale >= CommunisTheme.sizes.chipWrapFontScale
    Side {
        if (stacked) {
            Column(Modifier.padding(vertical = spacing.xs)) {
                Picture(image, Modifier.fillMaxWidth(Mock.INSET_WIDTH).clip(shape))
                Row(Modifier.padding(top = spacing.xs, bottom = spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                    Tick()
                    Spacer(Modifier.width(spacing.xs))
                    Caption(note)
                }
            }
        } else {
            Row(Modifier.padding(top = spacing.xs, bottom = spacing.lg), verticalAlignment = Alignment.Bottom) {
                Picture(image, Modifier.fillMaxWidth(Mock.INSET_WIDTH).clip(shape))
                Spacer(Modifier.width(spacing.md))
                Column(Modifier.weight(1f)) {
                    Tick()
                    Spacer(Modifier.height(spacing.xs))
                    Caption(note)
                }
            }
        }
    }
}

@Composable
private fun Inset(s: SampleSet) {
    Header()
    Para(R.string.mockup_p1)
    Para(R.string.mockup_p2)
    InsetBlock(s.bench, R.string.mockup_note_inset)
    Para(R.string.mockup_p3)
}

/** Two prints with a paper edge, slightly turned and overlapping. Calm: two at most, small tilt, soft shadow. */
@Composable
private fun Print(image: SampleImage, caption: Int, tilt: Float, modifier: Modifier = Modifier) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    Column(
        modifier
            .rotate(tilt)
            .shadow(CommunisTheme.elevation.raised, CommunisTheme.shapeTokens.coverSmall)
            .clip(CommunisTheme.shapeTokens.coverSmall)
            .background(palette.raised)
            .border(BorderStroke(CommunisTheme.sizes.hairline, palette.hairline), CommunisTheme.shapeTokens.coverSmall)
            .padding(spacing.xs),
    ) {
        Picture(image, Modifier.fillMaxWidth())
        Caption(caption, Modifier.padding(top = spacing.xs, bottom = spacing.xxs))
    }
}

@Composable
private fun Scrapbook(s: SampleSet) {
    val spacing = CommunisTheme.spacing
    Header()
    Para(R.string.mockup_p1)
    Side {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = spacing.md)) {
            val full = maxWidth
            val w = full * Mock.PRINT_WIDTH
            val drop = w / s.coast.aspect * Mock.PRINT_OVERLAP_Y
            Box(Modifier.fillMaxWidth().height(drop + w / s.bench.aspect + spacing.xl + spacing.md)) {
                Print(s.coast, R.string.mockup_caption_print1, Mock.PRINT_TILT_LEFT, Modifier.width(w))
                Print(s.bench, R.string.mockup_caption_print2, Mock.PRINT_TILT_RIGHT, Modifier.width(w).offset(x = full * Mock.PRINT_OVERLAP_X, y = drop))
            }
        }
    }
    Para(R.string.mockup_p2)
    Para(R.string.mockup_p3)
}

@Composable
private fun AutoRhythm(s: SampleSet) {
    val spacing = CommunisTheme.spacing
    Side { Caption(R.string.mockup_auto_rule, Modifier.padding(top = spacing.md)) }
    Header()
    Para(R.string.mockup_p1)
    FullBleedImage(s.coast, R.string.mockup_caption_coast)
    WrapBlock(s.lighthouse, stringResource(R.string.mockup_p2))
    ImageRow(listOf(s.lavender, s.bench), R.string.mockup_caption_pair)
    Para(R.string.mockup_p3)
}

/** F in the editor: the picture in the body with its layout chip; tapping it offers the other layouts. */
@Composable
private fun AutoEditor(s: SampleSet) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    val shape = CommunisTheme.shapeTokens.coverSmall
    Side {
        Column(Modifier.padding(top = spacing.lg)) {
            Text(stringResource(R.string.mockup_editor_title), style = CommunisTheme.type.entryTitle, color = palette.ink)
            Spacer(Modifier.height(spacing.md))
            Text(stringResource(R.string.mockup_p1), style = CommunisTheme.type.body, color = palette.reading)
            Spacer(Modifier.height(spacing.md))
            Box {
                Picture(s.lighthouse, Modifier.fillMaxWidth(Mock.WRAP_WIDTH * 2).clip(shape).border(BorderStroke(CommunisTheme.sizes.hairline * 2, palette.accent), shape))
                Surface(
                    shape = CommunisTheme.shapeTokens.chip,
                    color = palette.raised,
                    border = BorderStroke(CommunisTheme.sizes.hairline, palette.accent),
                    modifier = Modifier.align(Alignment.TopStart).padding(spacing.xs),
                ) {
                    Text(
                        stringResource(R.string.mockup_layout_auto),
                        style = CommunisTheme.type.chipTitle,
                        color = palette.accentText,
                        modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xxs),
                    )
                }
            }
            Spacer(Modifier.height(spacing.sm))
            Text(stringResource(R.string.mockup_layout_label).uppercase(), style = CommunisTheme.type.sectionLabel, color = palette.faint)
            Spacer(Modifier.height(spacing.xs))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Chip(stringResource(R.string.mockup_layout_auto), true) {}
                Chip(stringResource(R.string.mockup_layout_full), false) {}
                Chip(stringResource(R.string.mockup_layout_pair), false) {}
                Chip(stringResource(R.string.mockup_layout_wrap), false) {}
                Chip(stringResource(R.string.mockup_layout_inset), false) {}
            }
            Spacer(Modifier.height(spacing.md))
            Text(stringResource(R.string.mockup_p2), style = CommunisTheme.type.body, color = palette.reading)
        }
    }
}
