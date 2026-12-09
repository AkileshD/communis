package io.github.akileshd.communis.core.common

import java.time.Duration
import java.time.Instant

/** How long ago something happened, in the coarse steps the UI shows ("2h ago"). */
sealed interface Ago {
    data object JustNow : Ago
    data class Minutes(val n: Long) : Ago
    data class Hours(val n: Long) : Ago
    data class Days(val n: Long) : Ago

    /** A week or more (or in the future): show the date instead. */
    data object Older : Ago

    companion object {
        fun between(then: Instant, now: Instant): Ago {
            val d = Duration.between(then, now)
            return when {
                d.isNegative -> if (d.abs() < Duration.ofMinutes(1)) JustNow else Older
                d < Duration.ofMinutes(1) -> JustNow
                d < Duration.ofHours(1) -> Minutes(d.toMinutes())
                d < Duration.ofDays(1) -> Hours(d.toHours())
                d < Duration.ofDays(7) -> Days(d.toDays())
                else -> Older
            }
        }
    }
}
