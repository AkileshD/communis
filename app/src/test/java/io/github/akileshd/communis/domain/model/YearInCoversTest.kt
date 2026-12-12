package io.github.akileshd.communis.domain.model

import io.github.akileshd.communis.testing.entryOn
import java.time.LocalDate
import java.time.Month
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Year in covers (DECISIONS.md #157). */
class YearInCoversTest {
    private fun on(id: String, y: Int, m: Int, d: Int) = entryOn(id, LocalDate.of(y, m, d))
    private val entries = listOf(on("a", 2026, 12, 8), on("b", 2026, 3, 30), on("c", 2026, 3, 2), on("d", 2024, 1, 1), on("e", 2026, 12, 31))

    @Test fun yearsWithEntriesNewestFirst() {
        assertEquals(listOf(2026, 2024), YearInCovers.years(entries))
        assertTrue(YearInCovers.years(emptyList()).isEmpty())
    }

    @Test fun monthsRunThroughTheYearAndEmptyOnesAreLeftOut() {
        val months = YearInCovers.months(entries, 2026)
        assertEquals(listOf(Month.MARCH, Month.DECEMBER), months.map { it.month })
        assertEquals(listOf("c", "b"), months[0].entries.map { it.id })
        assertEquals(listOf("a", "e"), months[1].entries.map { it.id })
        assertTrue(YearInCovers.months(entries, 2025).isEmpty())
    }

    @Test fun theShownYearFallsBackToTheNearestOneLeft() {
        val years = listOf(2026, 2024, 2020)
        assertEquals(2026, YearInCovers.shown(years, null))
        assertEquals(2024, YearInCovers.shown(years, 2024))
        assertEquals(2026, YearInCovers.shown(years, 2025))
        assertEquals(2020, YearInCovers.shown(years, 2010))
        assertNull(YearInCovers.shown(emptyList(), 2026))
    }
}
