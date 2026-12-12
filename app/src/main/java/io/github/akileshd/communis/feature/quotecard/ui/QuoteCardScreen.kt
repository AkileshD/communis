package io.github.akileshd.communis.feature.quotecard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisColors
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.color.ColorMath
import io.github.akileshd.communis.core.designsystem.component.LightStatusBarIcons
import io.github.akileshd.communis.core.designsystem.component.coverFrame
import io.github.akileshd.communis.core.designsystem.component.rememberLongDateFormatter
import io.github.akileshd.communis.core.designsystem.cover.CoverPalettes
import io.github.akileshd.communis.core.designsystem.cover.CoverTitle
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.core.designsystem.cover.EntryCover
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.motion.rememberReducedMotion
import io.github.akileshd.communis.feature.entry.ui.EntryField
import io.github.akileshd.communis.feature.entry.ui.EntryUiState
import io.github.akileshd.communis.feature.entry.ui.EntryViewModel
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.launch

/** The three calm variants, in swipe order (DECISIONS.md #144). */
enum class QuoteVariant { Cover, Field, Paper }

/** What the card shows; everything comes from the entry view's own state. */
data class QuoteCardUi(val quote: String, val title: String?, val date: LocalDate, val cover: CoverUi, val coverAspect: Float?, val field: EntryField)

@Composable
fun QuoteCardRoute(onClose: () -> Unit, viewModel: EntryViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ready = state as? EntryUiState.Ready
    val quote = ready?.highlight
    // Nothing to show any more (the entry or its highlight went): back to the entry.
    LaunchedEffect(state) { if (state !is EntryUiState.Loading && quote == null) onClose() }
    if (ready == null || quote == null) return
    QuoteCardScreen(QuoteCardUi(quote, ready.title, ready.experiencedOn, ready.cover, ready.coverAspect, ready.field), onClose)
}

/**
 * The highlight set large, full screen, inside the app only: nothing is saved or shared (DECISIONS.md
 * #130, #144). Swipe or tap the dots to change the variant; with animations off it switches without
 * sliding. Back or Close leaves.
 */
@Composable
fun QuoteCardScreen(card: QuoteCardUi, onClose: () -> Unit, start: QuoteVariant = QuoteVariant.Cover) {
    val variants = QuoteVariant.entries
    val still = rememberReducedMotion()
    var stillPage by rememberSaveable { mutableIntStateOf(start.ordinal) }
    val pager = rememberPagerState(initialPage = start.ordinal) { variants.size }
    val scope = rememberCoroutineScope()
    val page = if (still) stillPage else pager.currentPage
    val onPaper = variants[page] == QuoteVariant.Paper
    LightStatusBarIcons(light = !onPaper)
    Box(Modifier.fillMaxSize().background(CommunisColors.Night)) {
        if (still) {
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    var dragged = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragged = 0f },
                        onDragEnd = {
                            if (abs(dragged) > viewConfiguration.touchSlop * SWIPE_SLOPS) {
                                stillPage = (stillPage + if (dragged < 0) 1 else -1).coerceIn(0, variants.lastIndex)
                            }
                        },
                    ) { _, amount -> dragged += amount }
                },
            ) { Variant(variants[stillPage], card) }
        } else {
            HorizontalPager(pager, Modifier.fillMaxSize()) { Variant(variants[it], card) }
        }
        val ink = if (onPaper) CommunisColors.Night else CommunisColors.FieldInk
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(CommunisTheme.spacing.xs)) {
            Icon(CommunisIcons.Close, contentDescription = stringResource(R.string.quote_card_close), tint = ink, modifier = Modifier.size(CommunisTheme.sizes.icon))
        }
        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
            variants.indices.forEach { i ->
                val label = stringResource(R.string.quote_card_page, i + 1, variants.size)
                Box(
                    Modifier
                        .size(CommunisTheme.sizes.touchTarget)
                        .selectable(selected = i == page, role = Role.Tab) { if (still) stillPage = i else scope.launch { pager.animateScrollToPage(i) } }
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(CommunisTheme.sizes.quoteDot).background(ink.copy(alpha = if (i == page) 1f else DOT_OFF), CircleShape))
                }
            }
        }
    }
}

@Composable
private fun Variant(variant: QuoteVariant, card: QuoteCardUi) {
    when (variant) {
        QuoteVariant.Cover -> Box(Modifier.fillMaxSize()) {
            EntryCover(card.cover, CoverTitle.None, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(CommunisColors.Night.copy(alpha = remember { coverScrim() })))
            QuoteText(card, CommunisColors.FieldInk, CommunisColors.FieldInk, QUOTE_SHARE)
        }
        QuoteVariant.Field -> Box(Modifier.fillMaxSize().background(card.field.color)) {
            QuoteText(card, CommunisColors.FieldInk, card.field.label, QUOTE_SHARE_WITH_COVER) {
                val sizes = CommunisTheme.sizes
                val aspect = (card.coverAspect ?: sizes.defaultCoverAspect).coerceIn(MIN_COVER_ASPECT, MAX_COVER_ASPECT)
                EntryCover(
                    card.cover,
                    CoverTitle.None,
                    Modifier.padding(bottom = CommunisTheme.spacing.lg).height(sizes.quoteCoverHeight).aspectRatio(aspect).coverFrame(CommunisTheme.shapeTokens.coverSmall),
                )
            }
        }
        // Paper is paper in both themes.
        QuoteVariant.Paper -> CommunisTheme(darkTheme = false) {
            val palette = CommunisTheme.palette
            Box(Modifier.fillMaxSize().background(palette.background)) {
                QuoteText(card, palette.ink, palette.muted, QUOTE_SHARE) {
                    Box(Modifier.padding(bottom = CommunisTheme.spacing.lg).size(CommunisTheme.spacing.xxl, CommunisTheme.sizes.tabTickHeight).background(palette.accent))
                }
            }
        }
    }
}

/**
 * The quote in the middle with the title and date small under it. It starts at 28/38 and steps down
 * until it fits [share] of the height; if even the smallest doesn't, the card scrolls.
 */
@Composable
private fun QuoteText(card: QuoteCardUi, ink: Color, small: Color, share: Float, above: @Composable () -> Unit = {}) {
    val spacing = CommunisTheme.spacing
    val full = CommunisTheme.type.quoteCard
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        val width: Dp = minOf(maxWidth, CommunisTheme.sizes.readingColumnMax) - spacing.xl * 2
        val room = maxHeight * share
        val style: TextStyle = remember(card.quote, full, width, room, density) {
            val limits = with(density) { Constraints(maxWidth = width.roundToPx().coerceAtLeast(1)) }
            val steps = QUOTE_STEPS.map { full.copy(fontSize = full.fontSize * it, lineHeight = full.lineHeight * it) }
            steps.firstOrNull { measurer.measure(card.quote, it, constraints = limits).size.height <= with(density) { room.toPx() } } ?: steps.last()
        }
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                // Clear of Close above and the dots below.
                .padding(horizontal = spacing.xl, vertical = spacing.xxl + spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            above()
            Text(card.quote, style = style, color = ink, modifier = Modifier.widthIn(max = width))
            Spacer(Modifier.height(spacing.lg))
            card.title?.let { Text(it, style = CommunisTheme.type.cardTitle, color = ink, textAlign = TextAlign.Center) }
            Spacer(Modifier.height(spacing.xxs))
            Text(rememberLongDateFormatter().format(card.date), style = CommunisTheme.type.metaLarge, color = small, textAlign = TextAlign.Center)
        }
    }
}

/** How dark the scrim over the cover is: enough for the quote on the brightest picture possible (tested). */
internal fun coverScrim(): Float = ColorMath.scrimAlpha(ink = CommunisColors.FieldInk.toArgb(), scrim = CommunisColors.Night.toArgb())

private val QUOTE_STEPS = listOf(1f, 0.86f, 0.72f, 0.61f)
private const val QUOTE_SHARE = 0.6f
private const val QUOTE_SHARE_WITH_COVER = 0.45f
private const val DOT_OFF = 0.4f
private const val SWIPE_SLOPS = 4
private const val MIN_COVER_ASPECT = 0.5f
private const val MAX_COVER_ASPECT = 1.8f

private fun previewCard(quote: String): QuoteCardUi {
    val cover = CoverUi.Default(CoverPalettes.forEntry("dusk", "x"), "Perfect Days")
    return QuoteCardUi(quote, "Perfect Days", LocalDate.of(2026, 12, 6), cover, null, EntryField.from(EntryField.baseFor(cover)))
}

@Preview(heightDp = 812, widthDp = 375)
@Composable
private fun QuoteCardCoverPreview() = CommunisTheme { QuoteCardScreen(previewCard("Next time is next time. Now is now."), {}) }

@Preview(heightDp = 812, widthDp = 375)
@Composable
private fun QuoteCardFieldPreview() = CommunisTheme { QuoteCardScreen(previewCard("Next time is next time. Now is now."), {}, QuoteVariant.Field) }

@Preview(heightDp = 812, widthDp = 375, fontScale = 2f)
@Composable
private fun QuoteCardPaperLargePreview() = CommunisTheme { QuoteCardScreen(previewCard("Next time is next time. Now is now. ".repeat(6).trim()), {}, QuoteVariant.Paper) }
