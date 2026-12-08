package io.github.akileshd.communis.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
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
)

/** Fixed component sizes. Touch targets never go below [touchTarget] (DESIGN.md: ≥ 48dp). */
@Immutable
data class Sizes(
    val touchTarget: Dp = 48.dp,
    val icon: Dp = 24.dp,
    val createButton: Dp = 56.dp,
    val bottomBarHeight: Dp = 72.dp,
    val readingColumnMax: Dp = 640.dp,
    /** Home "Recent" cards: height as a fraction of the screen (DECISIONS.md #58: 35–40%). */
    val recentCardHeightFraction: Float = 0.38f,
    /** Recent card width / height. */
    val recentCardAspect: Float = 0.7f,
    val pinnedCardWidth: Dp = 104.dp,
    val pinnedCardHeight: Dp = 140.dp,
    /** "All entries" strip thumbnails; also a touch target. */
    val thumbnail: Dp = 48.dp,
    val avatar: Dp = 40.dp,
    /** Home header logo (design/logo, wide pill): max height; it is centred and fills the width between the side controls. */
    val logoMaxHeight: Dp = 96.dp,
    /** Entry view header height as a fraction of the screen. */
    val entryHeaderFraction: Float = 0.56f,
    /** Minimum card width in the "See all" grid. */
    val gridCardMinWidth: Dp = 156.dp,
    /** Hairline rules (e.g. the editor toolbar top edge). */
    val hairline: Dp = 1.dp,
)

/** Elevation is used sparingly: most separation comes from tone and space, not shadow. */
@Immutable
data class Elevation(
    val none: Dp = 0.dp,
    val low: Dp = 1.dp,
    val raised: Dp = 4.dp,
)

/** Motion durations in ms. Short and quiet; honour "remove animations" settings when animating. */
@Immutable
data class Motion(
    val short: Int = 120,
    val medium: Int = 220,
    val long: Int = 320,
)

/** Small radii: editorial, printed-matter feel rather than pill-shaped cards. */
internal val CommunisShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

internal val LocalSpacing = staticCompositionLocalOf { Spacing() }
internal val LocalSizes = staticCompositionLocalOf { Sizes() }
internal val LocalElevation = staticCompositionLocalOf { Elevation() }
internal val LocalMotion = staticCompositionLocalOf { Motion() }
