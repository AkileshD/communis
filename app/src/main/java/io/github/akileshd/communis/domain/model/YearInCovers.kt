package io.github.akileshd.communis.domain.model

import java.time.Month

/** Archive → Year in covers (DECISIONS.md #157): a year's entries by "experienced on", month by month. */
object YearInCovers {
    data class MonthOfEntries(val month: Month, val entries: List<Entry>)

    /** Years that have entries, newest first. */
    fun years(entries: List<Entry>): List<Int> = entries.map { it.experiencedOn.year }.distinct().sortedDescending()

    /** [year]'s entries in date order (written order within a day), January first; empty months are left out. */
    fun months(entries: List<Entry>, year: Int): List<MonthOfEntries> =
        entries.filter { it.experiencedOn.year == year }
            .sortedWith(compareBy<Entry> { it.experiencedOn }.thenBy { it.createdAt }.thenBy { it.id })
            .groupBy { it.experiencedOn.month }
            .map { (month, list) -> MonthOfEntries(month, list) }

    /** The year to show: [wanted] if it still has entries, else the nearest that does (the later one if two are as near). */
    fun shown(years: List<Int>, wanted: Int?): Int? =
        if (wanted == null) years.firstOrNull() else years.minWithOrNull(compareBy({ kotlin.math.abs(it - wanted) }, { -it }))
}
