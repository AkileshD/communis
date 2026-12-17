package io.github.akileshd.communis.core.designsystem

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Spacing scale (DESIGN.md: 4/8/12/16/24/32/48). Pick deliberately; don't default to [md]. */
@Immutable
data class Spacing(
    val xxs: Dp = 4.dp,
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 24.dp,
    val xl: Dp = 32.dp,
    val xxl: Dp = 48.dp,
    /** Home's side margin (header logo, section rows, card rows). */
    val gutter: Dp = 20.dp,
    /** Gap around 40×56 thumbnails (On this day); each thumbnail's tap area includes it. */
    val thumbGap: Dp = 6.dp,
)

/** Fixed component sizes (DESIGN.md → Visual system). Touch targets never go below [touchTarget]. */
@Immutable
data class Sizes(
    val touchTarget: Dp = 48.dp,
    /** Line icons are drawn at 22 dp inside a 48 dp target. */
    val icon: Dp = 22.dp,
    val createButtonWidth: Dp = 56.dp,
    val createButtonHeight: Dp = 40.dp,
    val bottomBarHeight: Dp = 64.dp,
    val tabTickWidth: Dp = 12.dp,
    val tabTickHeight: Dp = 2.dp,
    /** Gap between a tab icon and its tick. */
    val tabTickGap: Dp = 5.dp,
    val readingColumnMax: Dp = 640.dp,
    val headerHeight: Dp = 64.dp,
    /** Home header logo (design/logo, wide pill): max height; left-aligned. */
    val logoMaxHeight: Dp = 96.dp,
    val avatar: Dp = 40.dp,
    /** Home "Recent" cover at its reference size; scaled so the card is ≈ [recentCardHeightFraction] of the screen. */
    val recentCoverWidth: Dp = 214.dp,
    val recentCoverHeight: Dp = 272.dp,
    val recentCardHeightFraction: Float = 0.55f,
    /** The next Recent card always shows at least this much (#181). */
    val recentMinPeek: Dp = 8.dp,
    /** Home's Open a memory row (#182). */
    val memoryButtonHeight: Dp = 56.dp,
    val pinnedChipHeight: Dp = 56.dp,
    val pinnedCoverWidth: Dp = 34.dp,
    val pinnedCoverHeight: Dp = 44.dp,
    val pinnedChipMaxWidth: Dp = 220.dp,
    /** Archive's larger pinned chips and folder rows (#104). */
    val pinnedChipLargeHeight: Dp = 72.dp,
    val pinnedCoverLargeWidth: Dp = 46.dp,
    val pinnedCoverLargeHeight: Dp = 60.dp,
    val pinnedChipLargeMaxWidth: Dp = 260.dp,
    val folderRowHeight: Dp = 64.dp,
    val folderIcon: Dp = 26.dp,
    val thumbWidth: Dp = 40.dp,
    val thumbHeight: Dp = 56.dp,
    /** Thread strip covers on the entry view, smaller than list thumbs so the text leads (#178). */
    val threadThumbWidth: Dp = 30.dp,
    val threadThumbHeight: Dp = 42.dp,
    /** Home Recent: covers either side of the centred one are drawn at this scale (#178). */
    val recentSideScale: Float = 0.9f,
    val keepWritingHeight: Dp = 52.dp,
    /** A stamp (#166): at least this tall, its icon this size. */
    val stampHeight: Dp = 32.dp,
    val stampIcon: Dp = 14.dp,
    /** Entry hero (colour field) height with and without a highlight. */
    val heroWithHighlight: Dp = 390.dp,
    val heroPlain: Dp = 280.dp,
    val heroControl: Dp = 44.dp,
    /** Hero image: max width is the screen minus this, max height [heroImageMaxHeight]. */
    val heroImageInset: Dp = 72.dp,
    val heroImageMaxHeight: Dp = 184.dp,
    /** Scrolling away, the hero image shrinks to this scale and fades (#178). */
    val heroCollapsedScale: Float = 0.7f,
    val heroImageShadow: Dp = 16.dp,
    /** Default covers in the hero are drawn at the Recent card's ratio. */
    val defaultCoverAspect: Float = 214f / 272f,
    /** Body quote blocks. */
    val quoteIndent: Dp = 22.dp,
    /** Minimum card width in the "See all" grid. */
    val gridCardMinWidth: Dp = 156.dp,
    val hairline: Dp = 1.dp,
    /** Diary (#234): row height, the day box, the 2:3 cover, the month band and its tab underline. */
    val diaryRowHeight: Dp = 72.dp,
    val diaryDayBox: Dp = 48.dp,
    val diaryCoverWidth: Dp = 40.dp,
    val diaryCoverHeight: Dp = 60.dp,
    val diaryMonthBand: Dp = 32.dp,
    val diaryTabUnderline: Dp = 2.dp,
    /** Voice block (Round 1): play button, waveform height, bar width/gap, marker tick. */
    val voicePlay: Dp = 40.dp,
    val waveformHeight: Dp = 40.dp,
    val waveformBar: Dp = 2.dp,
    val waveformGap: Dp = 2.dp,
    val markerTick: Dp = 6.dp,
    /** Recording sheet's live waveform. */
    val liveWaveformHeight: Dp = 64.dp,
    /** From this font scale up, the Search chip row wraps instead of scrolling (#117). */
    val chipWrapFontScale: Float = 1.3f,
    /** Inline images (#137), as fractions of the reading column: wrap, inset, scrapbook print. */
    val inlineWrapFraction: Float = 0.45f,
    val inlineInsetFraction: Float = 0.62f,
    val inlinePrintFraction: Float = 0.62f,
    /** The editor's selected-image outline (2 dp Marigold, DESIGN.md → Editor). */
    val selectedOutline: Dp = 2.dp,
    /** Backup and restore progress bar (2 dp Marigold on Hairline, DESIGN.md → Phase 5). */
    val progressBar: Dp = 2.dp,
    /** Drawing screen colour swatch (#143). */
    val swatch: Dp = 28.dp,
    /** Year in covers (#157): smallest cover width in the grid. */
    val yearCoverMinWidth: Dp = 72.dp,
    /** Quote card (#144): the small cover on the colour field, and the variant dots. */
    val quoteCoverHeight: Dp = 140.dp,
    val quoteDot: Dp = 6.dp,
)

/** Elevation is used sparingly: Home has no shadows; only the entry hero image and menus lift. */
@Immutable
data class Elevation(
    val none: Dp = 0.dp,
    val low: Dp = 1.dp,
    val raised: Dp = 4.dp,
)

/** Motion (DESIGN.md → Motion). Durations in ms. With animations off, only crossfades run. */
@Immutable
data class Motion(
    val tabSwitch: Int = 120,
    val sharedBounds: Int = 320,
    val fieldFade: Int = 180,
    val highlightDelay: Int = 60,
    val press: Int = 90,
    val pressScale: Float = 0.97f,
    val short: Int = 120,
    val medium: Int = 220,
    /** Material "emphasized decelerate". */
    val emphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f),
)

/** Corner radii per component (DESIGN.md → Visual system). */
@Immutable
data class CommunisShapeTokens(
    /**
     * Large pictures (#115): Recent and See all cards, grid covers, the entry view image. Used
     * everywhere such a picture is clipped or outlined, so the hairline follows the same curve.
     */
    val coverLarge: Shape = RoundedCornerShape(12.dp),
    /** Small pictures (#115): pinned chip covers and every thumbnail of 56 dp or less. */
    val coverSmall: Shape = RoundedCornerShape(6.dp),
    val chip: Shape = RoundedCornerShape(8.dp),
    val keepWriting: Shape = RoundedCornerShape(10.dp),
    val createButton: Shape = RoundedCornerShape(12.dp),
)

/** Small radii: editorial, printed-matter feel rather than pill-shaped cards. */
internal val CommunisShapes = Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

internal val LocalSpacing = staticCompositionLocalOf { Spacing() }
internal val LocalSizes = staticCompositionLocalOf { Sizes() }
internal val LocalElevation = staticCompositionLocalOf { Elevation() }
internal val LocalMotion = staticCompositionLocalOf { Motion() }
internal val LocalShapeTokens = staticCompositionLocalOf { CommunisShapeTokens() }
