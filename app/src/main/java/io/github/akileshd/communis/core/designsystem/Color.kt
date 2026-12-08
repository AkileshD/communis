package io.github.akileshd.communis.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Placeholder palette (Phase 0): warm paper neutrals, ink text, one muted vermilion accent.
// Final palette is an open question in DESIGN.md. Every Material role is set explicitly so
// no default purple/tonal colour can leak in. Dynamic colour (Material You) is off.
// Window colours in res/values*/colors.xml must match Paper/Night here.

private object Palette {
    val Paper = Color(0xFFF4F1EA)
    val PaperRaised = Color(0xFFFBF9F4)
    val PaperSunken = Color(0xFFEAE6DD)
    val PaperLine = Color(0xFFD6D0C4)
    val Ink = Color(0xFF1C1B19)
    val InkMuted = Color(0xFF5E5950)
    val InkFaint = Color(0xFF8C867B)

    val Night = Color(0xFF141312)
    val NightRaised = Color(0xFF1E1C1A)
    val NightSunken = Color(0xFF0E0D0C)
    val NightLine = Color(0xFF3A3632)
    val Bone = Color(0xFFECE7DE)
    val BoneMuted = Color(0xFFB3ACA0)
    val BoneFaint = Color(0xFF7E776C)

    val Vermilion = Color(0xFF9E3B26)
    val VermilionSoft = Color(0xFFF1DDD5)
    val VermilionNight = Color(0xFFE4957C)
    val VermilionDeep = Color(0xFF4A1B10)

    val Error = Color(0xFFA1271B)
    val ErrorSoft = Color(0xFFF6DAD5)
    val ErrorNight = Color(0xFFF2A397)
    val ErrorDeep = Color(0xFF5C130B)

    val Scrim = Color(0xFF000000)
}

internal val LightColors: ColorScheme = lightColorScheme(
    primary = Palette.Vermilion,
    onPrimary = Palette.PaperRaised,
    primaryContainer = Palette.VermilionSoft,
    onPrimaryContainer = Palette.VermilionDeep,
    inversePrimary = Palette.VermilionNight,
    secondary = Palette.InkMuted,
    onSecondary = Palette.PaperRaised,
    secondaryContainer = Palette.PaperSunken,
    onSecondaryContainer = Palette.Ink,
    tertiary = Palette.InkMuted,
    onTertiary = Palette.PaperRaised,
    tertiaryContainer = Palette.PaperSunken,
    onTertiaryContainer = Palette.Ink,
    background = Palette.Paper,
    onBackground = Palette.Ink,
    surface = Palette.Paper,
    onSurface = Palette.Ink,
    surfaceVariant = Palette.PaperSunken,
    onSurfaceVariant = Palette.InkMuted,
    surfaceTint = Palette.Paper,
    inverseSurface = Palette.Ink,
    inverseOnSurface = Palette.Paper,
    error = Palette.Error,
    onError = Palette.PaperRaised,
    errorContainer = Palette.ErrorSoft,
    onErrorContainer = Palette.ErrorDeep,
    outline = Palette.InkFaint,
    outlineVariant = Palette.PaperLine,
    scrim = Palette.Scrim,
    surfaceBright = Palette.PaperRaised,
    surfaceDim = Palette.PaperSunken,
    surfaceContainerLowest = Palette.PaperRaised,
    surfaceContainerLow = Palette.Paper,
    surfaceContainer = Palette.Paper,
    surfaceContainerHigh = Palette.PaperSunken,
    surfaceContainerHighest = Palette.PaperSunken,
)

internal val DarkColors: ColorScheme = darkColorScheme(
    primary = Palette.VermilionNight,
    onPrimary = Palette.VermilionDeep,
    primaryContainer = Palette.VermilionDeep,
    onPrimaryContainer = Palette.VermilionSoft,
    inversePrimary = Palette.Vermilion,
    secondary = Palette.BoneMuted,
    onSecondary = Palette.Night,
    secondaryContainer = Palette.NightRaised,
    onSecondaryContainer = Palette.Bone,
    tertiary = Palette.BoneMuted,
    onTertiary = Palette.Night,
    tertiaryContainer = Palette.NightRaised,
    onTertiaryContainer = Palette.Bone,
    background = Palette.Night,
    onBackground = Palette.Bone,
    surface = Palette.Night,
    onSurface = Palette.Bone,
    surfaceVariant = Palette.NightRaised,
    onSurfaceVariant = Palette.BoneMuted,
    surfaceTint = Palette.Night,
    inverseSurface = Palette.Bone,
    inverseOnSurface = Palette.Night,
    error = Palette.ErrorNight,
    onError = Palette.ErrorDeep,
    errorContainer = Palette.ErrorDeep,
    onErrorContainer = Palette.ErrorSoft,
    outline = Palette.BoneFaint,
    outlineVariant = Palette.NightLine,
    scrim = Palette.Scrim,
    surfaceBright = Palette.NightRaised,
    surfaceDim = Palette.NightSunken,
    surfaceContainerLowest = Palette.NightSunken,
    surfaceContainerLow = Palette.Night,
    surfaceContainer = Palette.Night,
    surfaceContainerHigh = Palette.NightRaised,
    surfaceContainerHighest = Palette.NightRaised,
)
