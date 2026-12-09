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
 * The only entry point for styling (DESIGN.md → Visual system). Dark is the reference theme, light
 * is provisional (#86); dynamic colour is off on purpose. Follows the system setting.
 */
@Composable
fun CommunisTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    CompositionLocalProvider(
        LocalCommunisColors provides palette,
        LocalCommunisType provides CommunisType(),
        LocalShapeTokens provides CommunisShapeTokens(),
        LocalSpacing provides Spacing(),
        LocalSizes provides Sizes(),
        LocalElevation provides Elevation(),
        LocalMotion provides Motion(),
    ) {
        MaterialTheme(
            colorScheme = palette.toMaterial(),
            typography = CommunisTypography,
            shapes = CommunisShapes,
            content = content,
        )
    }
}

/** Token accessors: `CommunisTheme.palette.ink`, `CommunisTheme.type.cardTitle`, `CommunisTheme.spacing.lg`, … */
object CommunisTheme {
    val palette: CommunisColors
        @Composable @ReadOnlyComposable get() = LocalCommunisColors.current
    val type: CommunisType
        @Composable @ReadOnlyComposable get() = LocalCommunisType.current
    val shapeTokens: CommunisShapeTokens
        @Composable @ReadOnlyComposable get() = LocalShapeTokens.current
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
