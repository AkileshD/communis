package io.github.akileshd.communis.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Palette (DECISIONS.md #81, #86; DESIGN.md → Visual system). Dark is the reference theme; light is
// provisional. Marigold is the only accent. Dynamic colour (Material You) stays off.
// Window colours in res/values*/colors.xml must match Night/Paper here.

private object Palette {
    // Dark
    val Night = Color(0xFF0B0D10)
    val Raised = Color(0xFF15181E)
    val Hairline = Color(0xFF1C2027)
    val ChipStroke = Color(0xFF232831)
    val Ink = Color(0xFFF2F4F7)
    val Reading = Color(0xFFDADDE2)
    val Muted = Color(0xFFA3ABB7)
    val Faint = Color(0xFF7F8794)
    val Marigold = Color(0xFFF4C34F)
    val ErrorNight = Color(0xFFF2A397)

    // Light (provisional)
    val Paper = Color(0xFFF6F5F2)
    val PaperRaised = Color(0xFFFFFFFF)
    val PaperHairline = Color(0xFFE4E2DC)
    val PaperChipStroke = Color(0xFFD9D6CF)
    val PaperInk = Color(0xFF0B0D10)
    val PaperReading = Color(0xFF1F242B)
    val PaperMuted = Color(0xFF4A515C)
    val PaperFaint = Color(0xFF5E6672)
    val MarigoldText = Color(0xFF7A5800)
    val ErrorDay = Color(0xFFA1271B)

    /** Meta text on the Keep writing pill (Ink surface in dark, Night surface in light). */
    val KeepWritingMetaDark = Color(0xFF4A515C)
    val KeepWritingMetaLight = Color(0xFFA3ABB7)

    val Scrim = Color(0xFF000000)
}

/**
 * The app's colour roles. Use these (`CommunisTheme.palette`) rather than Material roles in new
 * code; the Material scheme below only keeps stock components (dialogs, date picker) on palette.
 */
@Immutable
data class CommunisColors(
    val isDark: Boolean,
    val background: Color,
    val raised: Color,
    val hairline: Color,
    val chipStroke: Color,
    val ink: Color,
    val reading: Color,
    val muted: Color,
    /** Lowest colour allowed for text. */
    val faint: Color,
    /** Accent fill: the (+) and the active-tab tick. Marigold in both themes. */
    val accent: Color,
    val onAccent: Color,
    /** Accent used as text or a line icon on [background]. */
    val accentText: Color,
    val error: Color,
    /** Keep writing pill: Ink surface, background-coloured text. */
    val inverseSurface: Color,
    val onInverseSurface: Color,
    val inverseMeta: Color,
    /** Action text (e.g. Undo) on [inverseSurface]. */
    val inverseAccentText: Color,
) {
    /** Every text-on-background pair the UI uses; a unit test checks each is ≥ 4.5:1. */
    fun textPairs(): List<Triple<String, Color, Color>> = listOf(
        Triple("ink/background", ink, background),
        Triple("reading/background", reading, background),
        Triple("muted/background", muted, background),
        Triple("faint/background", faint, background),
        Triple("accentText/background", accentText, background),
        Triple("error/background", error, background),
        Triple("ink/raised", ink, raised),
        Triple("muted/raised", muted, raised),
        Triple("faint/raised", faint, raised),
        Triple("onAccent/accent", onAccent, accent),
        Triple("onInverse/inverse", onInverseSurface, inverseSurface),
        Triple("inverseMeta/inverse", inverseMeta, inverseSurface),
        Triple("inverseAccent/inverse", inverseAccentText, inverseSurface),
    )

    companion object {
        /** Text on the entry view's colour field: always light, the field is darkened to suit (#83). */
        val FieldInk: Color = Palette.Ink

        /** Entry view controls on the field: Night at 35%. */
        val FieldControl: Color = Palette.Night.copy(alpha = 0.35f)

        /** Inner hairline on covers (white at 9%, 10% on the entry hero). */
        val CoverEdge: Color = Color.White

        /** The image viewer and quote card are dark in both themes (#144, #145), like the entry field. */
        val Night: Color = Palette.Night
    }
}

internal val DarkPalette = CommunisColors(
    isDark = true,
    background = Palette.Night,
    raised = Palette.Raised,
    hairline = Palette.Hairline,
    chipStroke = Palette.ChipStroke,
    ink = Palette.Ink,
    reading = Palette.Reading,
    muted = Palette.Muted,
    faint = Palette.Faint,
    accent = Palette.Marigold,
    onAccent = Palette.Night,
    accentText = Palette.Marigold,
    error = Palette.ErrorNight,
    inverseSurface = Palette.Ink,
    onInverseSurface = Palette.Night,
    inverseMeta = Palette.KeepWritingMetaDark,
    inverseAccentText = Palette.MarigoldText,
)

internal val LightPalette = CommunisColors(
    isDark = false,
    background = Palette.Paper,
    raised = Palette.PaperRaised,
    hairline = Palette.PaperHairline,
    chipStroke = Palette.PaperChipStroke,
    ink = Palette.PaperInk,
    reading = Palette.PaperReading,
    muted = Palette.PaperMuted,
    faint = Palette.PaperFaint,
    accent = Palette.Marigold,
    onAccent = Palette.Night,
    accentText = Palette.MarigoldText,
    error = Palette.ErrorDay,
    inverseSurface = Palette.PaperInk,
    onInverseSurface = Palette.Paper,
    inverseMeta = Palette.KeepWritingMetaLight,
    inverseAccentText = Palette.Marigold,
)

internal val LocalCommunisColors = staticCompositionLocalOf { DarkPalette }

/** Material roles mapped onto the palette so stock components never show default purple. */
internal fun CommunisColors.toMaterial(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accentText,
        onPrimary = background,
        primaryContainer = raised,
        onPrimaryContainer = ink,
        inversePrimary = accent,
        secondary = muted,
        onSecondary = background,
        secondaryContainer = raised,
        onSecondaryContainer = ink,
        tertiary = muted,
        onTertiary = background,
        tertiaryContainer = raised,
        onTertiaryContainer = ink,
        background = background,
        onBackground = ink,
        surface = background,
        onSurface = ink,
        surfaceVariant = raised,
        onSurfaceVariant = muted,
        surfaceTint = background,
        inverseSurface = inverseSurface,
        inverseOnSurface = onInverseSurface,
        error = error,
        onError = background,
        errorContainer = raised,
        onErrorContainer = error,
        outline = faint,
        outlineVariant = hairline,
        scrim = Palette.Scrim,
        surfaceBright = raised,
        surfaceDim = background,
        surfaceContainerLowest = background,
        surfaceContainerLow = background,
        surfaceContainer = raised,
        surfaceContainerHigh = raised,
        surfaceContainerHighest = raised,
    )
}
