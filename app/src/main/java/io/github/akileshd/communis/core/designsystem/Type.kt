package io.github.akileshd.communis.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.akileshd.communis.R

// Bundled OFL typefaces (DECISIONS.md #80, #89): Inter Tight for all UI, Literata for reading.
// Roman only: no italic faces are bundled, so nothing in the UI is set in italics; a user's own
// _italic_ text is slanted by the platform.

internal val InterTight = FontFamily(
    Font(R.font.intertight_regular, FontWeight.Normal),
    Font(R.font.intertight_medium, FontWeight.Medium),
    Font(R.font.intertight_semibold, FontWeight.SemiBold),
    Font(R.font.intertight_bold, FontWeight.Bold),
)

internal val Literata = FontFamily(
    Font(R.font.literata_regular, FontWeight.Normal),
    Font(R.font.literata_medium, FontWeight.Medium),
)

/** Named type roles (DESIGN.md → Visual system → Type). Prefer these over Material roles. */
@Immutable
data class CommunisType(
    /** Section labels: caps, +12% tracking, Muted. */
    val sectionLabel: TextStyle = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.12.em),
    /** A stamp's word (#166, #176 d): drawn in capitals with +8% tracking, standing in for small caps. */
    val stamp: TextStyle = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.08.em),
    /** Home card titles. */
    val cardTitle: TextStyle = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    /** Pinned chip titles. */
    val chipTitle: TextStyle = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    /** Dates, word counts, counts: Faint. */
    val meta: TextStyle = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    val metaLarge: TextStyle = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    /** "See all" link and small actions. */
    val link: TextStyle = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    /** A full-width action row's label (Home's Open a memory, #182): Inter Tight 500, Ink. */
    val rowAction: TextStyle = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp),
    /** Keep writing label. */
    val action: TextStyle = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    val actionDetail: TextStyle = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 18.sp),
    /** Entry view date: caps, Marigold. */
    val entryDate: TextStyle = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.12.em),
    val entryTitle: TextStyle = TextStyle(fontFamily = Literata, fontWeight = FontWeight.Medium, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.01).em),
    val body: TextStyle = TextStyle(fontFamily = Literata, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 29.sp),
    val highlight: TextStyle = TextStyle(fontFamily = Literata, fontWeight = FontWeight.Normal, fontSize = 18.sp, lineHeight = 28.sp, textAlign = TextAlign.Center),
    /** Serif title on default covers (large cards and the entry hero). */
    val quoteCard: TextStyle = TextStyle(fontFamily = Literata, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 38.sp, textAlign = TextAlign.Center),
    val coverTitle: TextStyle = TextStyle(fontFamily = Literata, fontWeight = FontWeight.Medium, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.01).em),
    val coverTitleSmall: TextStyle = TextStyle(fontFamily = Literata, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 22.sp),
    val coverInitial: TextStyle = TextStyle(fontFamily = Literata, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 22.sp),
    /** Recording sheet timer (Round 1): the display serif, tabular figures. */
    val recordTimer: TextStyle = TextStyle(fontFamily = Literata, fontWeight = FontWeight.Medium, fontSize = 48.sp, lineHeight = 56.sp, fontFeatureSettings = "tnum"),
    /** Voice block times: Meta with tabular figures. */
    val voiceTime: TextStyle = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, fontFeatureSettings = "tnum"),
    /** Marker rows under a voice block. */
    val markerRow: TextStyle = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp, fontFeatureSettings = "tnum"),
    /** Diary (#234): the day in its box, the entry title, the month band. */
    val diaryDay: TextStyle = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Normal, fontSize = 22.sp, lineHeight = 26.sp, fontFeatureSettings = "tnum"),
    val diaryTitle: TextStyle = TextStyle(fontFamily = Literata, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    val diaryMonth: TextStyle = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.12.em),
)

internal val LocalCommunisType = staticCompositionLocalOf { CommunisType() }

// Material roles, for stock components and screen chrome: all Inter Tight (UI). Reading text uses
// the named Literata roles above (entry title, body, highlight, cover titles, the editor).
internal val CommunisTypography = Typography(
    displayLarge = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Bold, fontSize = 52.sp, lineHeight = 60.sp, letterSpacing = (-0.01).em),
    displayMedium = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Bold, fontSize = 42.sp, lineHeight = 50.sp, letterSpacing = (-0.01).em),
    displaySmall = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.02).em),
    headlineLarge = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.01).em),
    headlineMedium = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = InterTight, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.12.em),
)
