package io.github.akileshd.communis.core.database

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConvertersTest {
    private val c = Converters()

    @Test fun instantRoundTripsAtMillis() {
        val t = Instant.parse("2026-12-08T10:15:30.123Z")
        assertEquals(t, c.epochMillisToInstant(c.instantToEpochMillis(t)))
    }

    @Test fun localDateRoundTrips() {
        listOf(LocalDate.of(1970, 1, 1), LocalDate.of(1899, 12, 31), LocalDate.of(2026, 2, 28)).forEach {
            assertEquals(it, c.epochDayToLocalDate(c.localDateToEpochDay(it)))
        }
    }

    @Test fun nullsPassThrough() {
        assertNull(c.instantToEpochMillis(null))
        assertNull(c.epochMillisToInstant(null))
        assertNull(c.localDateToEpochDay(null))
        assertNull(c.epochDayToLocalDate(null))
    }
}
