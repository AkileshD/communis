package io.github.akileshd.communis.core.common

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class AgoTest {
    private val now = Instant.parse("2026-12-09T12:00:00Z")
    private fun ago(d: Duration) = Ago.between(now - d, now)

    @Test
    fun steps() {
        assertEquals(Ago.JustNow, ago(Duration.ofSeconds(30)))
        assertEquals(Ago.Minutes(5), ago(Duration.ofMinutes(5)))
        assertEquals(Ago.Hours(2), ago(Duration.ofMinutes(150)))
        assertEquals(Ago.Days(3), ago(Duration.ofDays(3)))
        assertEquals(Ago.Older, ago(Duration.ofDays(7)))
    }

    @Test
    fun clockSkewIsJustNowOrOlder() {
        assertEquals(Ago.JustNow, ago(Duration.ofSeconds(-20)))
        assertEquals(Ago.Older, ago(Duration.ofHours(-3)))
    }
}
