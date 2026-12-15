package io.github.akileshd.communis.feature.home

import io.github.akileshd.communis.feature.home.domain.MemoryShuffle
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Home's Open a memory (DECISIONS.md #182) uses Archive's rule (#158) with its own shown-set. */
class MemoryShuffleTest {
    /** A "random" source that always picks the first candidate, so the order is predictable. */
    private object First : Random() {
        override fun nextBits(bitCount: Int): Int = 0
    }

    @Test fun emptyPoolGivesNothing() {
        assertNull(MemoryShuffle(First).pick(emptyList()))
    }

    @Test fun noRepeatUntilAllWereOpened() {
        val shuffle = MemoryShuffle(First)
        val pool = listOf("a", "b", "c")
        assertEquals(listOf("a", "b", "c"), List(3) { shuffle.pick(pool) })
        // All shown: starts over, but not with "c", the one just opened.
        assertEquals("a", shuffle.pick(pool))
    }

    @Test fun aLoneMemoryCanRepeat() {
        val shuffle = MemoryShuffle(First)
        repeat(3) { assertEquals("only", shuffle.pick(listOf("only"))) }
    }

    @Test fun thePoolMayChangeBetweenTaps() {
        val shuffle = MemoryShuffle(First)
        assertEquals("a", shuffle.pick(listOf("a", "b")))
        // "a" was deleted and "z" became old enough: "b" or "z", never "a".
        val next = shuffle.pick(listOf("b", "z"))
        assertTrue(next == "b" || next == "z")
    }

    @Test fun manyRandomRoundsNeverRepeatWithinARound() {
        val shuffle = MemoryShuffle(Random(42))
        val pool = (1..20).map { "e$it" }
        repeat(5) { assertEquals(pool.toSet(), List(20) { shuffle.pick(pool) }.toSet()) }
    }
}
