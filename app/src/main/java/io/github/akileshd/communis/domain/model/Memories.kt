package io.github.akileshd.communis.domain.model

import java.time.LocalDate
import kotlin.random.Random

/** Archive → Shuffle a memory (DECISIONS.md #158). */
object Memories {
    /** Old enough to feel like a memory. */
    const val MIN_AGE_DAYS = 30L

    /** Entries old enough; never a letter still waiting (#160), even if a caller passes one. */
    fun pool(entries: List<Entry>, today: LocalDate): List<Entry> =
        entries.filter { it.experiencedOn <= today.minusDays(MIN_AGE_DAYS) && (it.opensOn == null || it.opensOn <= today) }

    /**
     * Adds a random id from [pool] to [seen] (whose last one is on screen). Nothing repeats until
     * all were shown; then it starts over, but never with the one just shown unless it is the only one.
     */
    fun next(pool: List<String>, seen: List<String>, random: Random): List<String> {
        if (pool.isEmpty()) return emptyList()
        val fresh = pool - seen.toSet()
        if (fresh.isNotEmpty()) return seen + fresh.random(random)
        return listOf((pool - setOfNotNull(seen.lastOrNull())).ifEmpty { pool }.random(random))
    }
}
