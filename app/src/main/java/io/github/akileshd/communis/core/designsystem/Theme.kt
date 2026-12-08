package io.github.akileshd.communis.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/**
 * The only entry point for styling. Light and dark are both first-class; dynamic colour is off
 * on purpose (it would bring back the generic Material look). Theme choice/default is open.
 */
@Composable
fun CommunisTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalSpacing provides Spacing(),
        LocalSizes provides Sizes(),
        LocalElevation provides Elevation(),
        LocalMotion provides Motion(),
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = CommunisTypography,
            shapes = CommunisShapes,
            content = content,
        )
    }
}

/** Token accessors: `CommunisTheme.spacing.lg`, `CommunisTheme.colors.primary`, … */
object CommunisTheme {
    val colors: ColorScheme
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme
    val typography: Typography
        @Composable @ReadOnlyComposable get() = MaterialTheme.typography
    val shapes: Shapes
        @Composable @ReadOnlyComposable get() = MaterialTheme.shapes
    val spacing: Spacing
        @Composable @ReadOnlyComposable get() = LocalSpacing.current
    val sizes: Sizes
        @Composable @ReadOnlyComposable get() = LocalSizes.current
    val elevation: Elevation
        @Composable @ReadOnlyComposable get() = LocalElevation.current
    val motion: Motion
        @Composable @ReadOnlyComposable get() = LocalMotion.current
}
