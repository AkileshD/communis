package io.github.akileshd.communis.domain.model

import java.time.LocalDate
import java.time.Period

/**
 * Archive → On this day (DECISIONS.md #59, #95): entries experienced on today's day of the month in
 * an earlier month or year. An entry dated the 29th–31st only appears in months that have that day
 * (skipped, not moved to the month's last day).
 */
object OnThisDay {
    fun matches(experiencedOn: LocalDate, today: LocalDate): Boolean =
        experiencedOn < today && experiencedOn.dayOfMonth == today.dayOfMonth

    /** Matching entries, most recent first (input order kept within a date). */
    fun select(entries: List<Entry>, today: LocalDate): List<Entry> =
        entries.filter { matches(it.experiencedOn, today) }.sortedByDescending { it.experiencedOn }

    /** How long ago, in whole months/years ("1 year ago", "3 months ago"). */
    sealed interface Ago {
        data class Years(val n: Int) : Ago
        data class Months(val n: Int) : Ago
    }

    fun ago(experiencedOn: LocalDate, today: LocalDate): Ago {
        val p = Period.between(experiencedOn, today)
        return if (p.years >= 1) Ago.Years(p.years) else Ago.Months(p.months.coerceAtLeast(1))
    }
}
