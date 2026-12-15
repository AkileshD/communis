package io.github.akileshd.communis.feature.home.domain

import io.github.akileshd.communis.domain.model.Memories
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * Home's Open a memory (DECISIONS.md #182): Archive's shuffle rule (#158), with its own shown-set
 * kept for the life of the process, so nothing repeats until every memory was opened.
 */
@Singleton
class MemoryShuffle @Inject constructor(private val random: Random) {
    private var seen: List<String> = emptyList()

    /** The next memory to open from [pool] (ids from [Memories.pool]); null when it is empty. */
    @Synchronized
    fun pick(pool: List<String>): String? {
        seen = Memories.next(pool, seen, random)
        return seen.lastOrNull()
    }
}
