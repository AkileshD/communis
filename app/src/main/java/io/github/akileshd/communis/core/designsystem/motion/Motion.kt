package io.github.akileshd.communis.core.designsystem.motion

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import io.github.akileshd.communis.core.designsystem.CommunisTheme

// The one place for motion plumbing (DESIGN.md → Motion, DECISIONS.md #90). Shared-element APIs are
// stable in Compose BOM 2026.12.00, so no experimental opt-in is needed; if one ever is, it goes here only.

/** True when the user turned animations off (system animator duration scale 0): crossfades only. */
@Composable
fun rememberReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** Remembers which section a cover was tapped in, so the entry hero morphs from that exact card. */
@Stable
class CoverOrigin {
    var section: String? by mutableStateOf(null)
}

/** Sections that show covers; part of the shared-element key so duplicates on one screen don't clash. */
object CoverSection {
    const val RECENT = "recent"
    const val PINNED = "pinned"
    const val GRID = "grid"
    const val ARCHIVE = "archive"
    const val FOLDER = "folder"
    const val SEARCH = "search"
    const val YEAR = "year"
    const val MEMORY = "memory"
    const val THEN_NOW = "then-now"
    const val DIARY = "diary"
}

private val LocalSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
private val LocalDestinationScope = compositionLocalOf<AnimatedVisibilityScope?> { null }
val LocalCoverOrigin = staticCompositionLocalOf { CoverOrigin() }

/** Wraps the nav host: enables card → entry shared bounds for everything inside. */
@Composable
fun CoverTransitions(content: @Composable () -> Unit) {
    val origin = remember { CoverOrigin() }
    SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedScope provides this, LocalCoverOrigin provides origin) {
            content()
        }
    }
}

/** Call inside each nav destination so its covers can take part in the transition. */
@Composable
fun AnimatedVisibilityScope.ProvideDestinationScope(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDestinationScope provides this, content = content)
}

fun coverKey(section: String, entryId: String): String = "cover/$section/$entryId"

/**
 * Shared bounds between a card's cover and the entry hero image (320 ms, emphasized decelerate).
 * No-op outside [CoverTransitions], without a [key], or with animations off.
 */
@Composable
fun Modifier.sharedCover(key: String?): Modifier {
    val shared = LocalSharedScope.current
    val destination = LocalDestinationScope.current
    if (key == null || shared == null || destination == null || rememberReducedMotion()) return this
    val motion = CommunisTheme.motion
    return with(shared) {
        this@sharedCover.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = destination,
            boundsTransform = { _, _ -> tween(motion.sharedBounds, easing = motion.emphasizedDecelerate) },
        )
    }
}

/** Press feedback: scale to 0.97 over 90 ms (off with animations off). */
@Composable
fun Modifier.pressScale(interactionSource: MutableInteractionSource): Modifier {
    if (rememberReducedMotion()) return this
    val motion = CommunisTheme.motion
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) motion.pressScale else 1f, tween(motion.press), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
