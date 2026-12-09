package io.github.akileshd.communis.domain.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnThisDayTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test fun sameDayInEarlierMonthsAndYears() {
        val today = d(2026, 12, 9)
        assertTrue(OnThisDay.matches(d(2026, 11, 9), today))
        assertTrue(OnThisDay.matches(d(2019, 3, 9), today))
        assertFalse(OnThisDay.matches(today, today))
        assertFalse(OnThisDay.matches(d(2027, 1, 9), today))
        assertFalse(OnThisDay.matches(d(2026, 11, 8), today))
    }

    @Test fun twentyNinthToThirtyFirstAreSkippedInShorterMonths() {
        // 28 Feb 2027: nothing dated the 29th-31st shows; 28th does.
        val feb28 = d(2027, 2, 28)
        assertFalse(OnThisDay.matches(d(2026, 12, 31), feb28))
        assertFalse(OnThisDay.matches(d(2026, 1, 29), feb28))
        assertTrue(OnThisDay.matches(d(2026, 1, 28), feb28))
        // 30 April: the 31st never matches, the 30th does.
        val apr30 = d(2026, 4, 30)
        assertFalse(OnThisDay.matches(d(2026, 3, 31), apr30))
        assertTrue(OnThisDay.matches(d(2026, 3, 30), apr30))
        // Leap day only shows on 29 Feb.
        assertTrue(OnThisDay.matches(d(2024, 2, 29), d(2028, 2, 29)))
        assertFalse(OnThisDay.matches(d(2024, 2, 29), d(2025, 3, 1)))
    }

    @Test fun agoInMonthsOrYears() {
        val today = d(2026, 12, 9)
        assertEquals(OnThisDay.Ago.Months(1), OnThisDay.ago(d(2026, 11, 9), today))
        assertEquals(OnThisDay.Ago.Months(11), OnThisDay.ago(d(2026, 1, 9), today))
        assertEquals(OnThisDay.Ago.Years(1), OnThisDay.ago(d(2025, 12, 9), today))
        assertEquals(OnThisDay.Ago.Years(7), OnThisDay.ago(d(2019, 6, 9), today))
    }
}
