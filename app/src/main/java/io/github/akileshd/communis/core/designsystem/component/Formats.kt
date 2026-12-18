package io.github.akileshd.communis.core.designsystem.component

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.common.Ago
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
private fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

@Composable
private fun rememberSkeletonFormatter(skeleton: String): DateTimeFormatter {
    val locale = currentLocale()
    return remember(locale, skeleton) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    }
}

/** "12 Mar 2026" in the user's locale. */
@Composable
fun rememberDateFormatter(): DateTimeFormatter {
    val locale = currentLocale()
    return remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
}

/** "17 Dec 2026, 09:00": an automatic backup in the restore list, on the phone's 12- or 24-hour clock. */
@Composable
fun rememberDateTimeFormatter(): DateTimeFormatter =
    rememberSkeletonFormatter(if (DateFormat.is24HourFormat(LocalContext.current)) "yMMMdHHmm" else "yMMMdhmma")

/** "Tue 8 Dec": card meta. */
@Composable
fun rememberShortDateFormatter(): DateTimeFormatter = rememberSkeletonFormatter("EEEdMMM")

/** "8 Dec": under a cover in the thread strip (#167). */
@Composable
fun rememberDayMonthFormatter(): DateTimeFormatter = rememberSkeletonFormatter("dMMM")

/** "17 December": a diary row read aloud (#234). */
@Composable
fun rememberDayLongMonthFormatter(): DateTimeFormatter = rememberSkeletonFormatter("dMMMM")

/** "December 2026": a diary month band (shown in caps, #234). */
@Composable
fun rememberMonthYearFormatter(): DateTimeFormatter = rememberSkeletonFormatter("MMMMyyyy")

/** "Sunday 6 December 2026": entry view date (shown in caps). */
@Composable
fun rememberLongDateFormatter(): DateTimeFormatter = rememberSkeletonFormatter("EEEEdMMMMyyyy")

/** "December": a month on its own, as this language writes it standing alone. */
@Composable
fun rememberMonthFormatter(): DateTimeFormatter {
    val locale = currentLocale()
    return remember(locale) { DateTimeFormatter.ofPattern("LLLL", locale) }
}

/** "1,086 words". */
@Composable
fun wordCountText(count: Int): String {
    val locale = currentLocale()
    val number = remember(locale, count) { NumberFormat.getIntegerInstance(locale).format(count) }
    return pluralStringResource(R.plurals.word_count, count, number)
}

/** "11:02 pm" if [instant] is today, else "6 Dec" (with the year if it isn't this year). */
@Composable
fun editedText(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
    val time = rememberSkeletonFormatter(if (DateFormat.is24HourFormat(LocalContext.current)) "Hm" else "hma")
    val day = rememberSkeletonFormatter("dMMM")
    val dayYear = rememberSkeletonFormatter("dMMMyyyy")
    val at = instant.atZone(zone)
    val today = LocalDate.now(zone)
    return when {
        at.toLocalDate() == today -> time.format(at)
        at.year == today.year -> day.format(at)
        else -> dayYear.format(at)
    }
}

/** "2h ago"; a week or more shows the date. */
@Composable
fun agoText(then: Instant, now: Instant): String = when (val ago = Ago.between(then, now)) {
    Ago.JustNow -> stringResource(R.string.ago_just_now)
    is Ago.Minutes -> stringResource(R.string.ago_minutes, ago.n)
    is Ago.Hours -> stringResource(R.string.ago_hours, ago.n)
    is Ago.Days -> stringResource(R.string.ago_days, ago.n)
    Ago.Older -> rememberShortDateFormatter().format(then.atZone(ZoneId.systemDefault()))
}
