package io.github.akileshd.communis.domain.model

import io.github.akileshd.communis.testing.T0
import io.github.akileshd.communis.testing.entryOn
import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Shuffle a memory and Then and now (DECISIONS.md #158, #159). */
class LookingBackTest {
    private val today = LocalDate.of(2026, 12, 12)

    @Test fun onlyEntriesAMonthOldAreMemories() {
        val list = listOf(entryOn("new", today), entryOn("29", today.minusDays(29)), entryOn("30", today.minusDays(30)), entryOn("old", today.minusYears(3)), entryOn("future", today.plusDays(40)))
        assertEquals(listOf("30", "old"), Memories.pool(list, today).map { it.id })
    }

    @Test fun nothingRepeatsUntilAllWereShown() {
        val pool = (1..7).map { "e$it" }
        val random = Random(4)
        var seen = emptyList<String>()
        repeat(pool.size) { seen = Memories.next(pool, seen, random) }
        assertEquals(pool.toSet(), seen.toSet())
        assertEquals(pool.size, seen.size)
        repeat(50) {
            val last = seen.last()
            seen = Memories.next(pool, seen, random)
            assertNotEquals("never the same twice in a row", last, seen.last())
        }
    }

    @Test fun shuffleCopesWithOneNoneAndDeletedEntries() {
        assertEquals(listOf("a"), Memories.next(listOf("a"), listOf("a"), Random(1)))
        assertTrue(Memories.next(emptyList(), listOf("a"), Random(1)).isEmpty())
        assertEquals("b", Memories.next(listOf("a", "b"), listOf("gone", "a"), Random(1)).last())
    }

    private fun folder(id: String) = Folder(id, "F$id", T0, 0)
    @Test fun aWaitingLetterIsNeverAMemory() {
        val letter = e("letter", "To me", 400).copy(opensOn = today.plusDays(1))
        val opened = e("opened", "To me", 400).copy(opensOn = today)
        assertEquals(listOf("opened", "old"), Memories.pool(listOf(letter, opened, e("old", null, 60)), today).map { it.id })
    }

    private fun e(id: String, title: String?, daysAgo: Long) = entryOn(id, today.minusDays(daysAgo), title)
    private fun ids(pairs: List<ThenAndNow.Pairing>) = pairs.map { Triple(it.then.id, it.now.id, it.folder?.id) }

    @Test fun sameTitleGivesTheOldestAndTheNewest() {
        val list = listOf(e("a", "Perfect Days", 900), e("b", " perfect days ", 400), e("c", "PERFECT DAYS", 2), e("d", "Aftersun", 5), e("x", null, 700), e("y", null, 3))
        assertEquals(listOf(Triple("a", "c", null)), ids(ThenAndNow.pairs(list, emptyList(), emptyMap())))
    }

    @Test fun theSameDayIsNoPair() {
        assertTrue(ThenAndNow.pairs(listOf(e("a", "X", 5), e("b", "X", 5)), emptyList(), emptyMap()).isEmpty())
    }

    @Test fun foldersStepInWhenTheyHoldNoTitlePair() {
        val list = listOf(e("a", "X", 900), e("b", "X", 10), e("c", "Y", 800), e("d", "Z", 1), e("f", "W", 20))
        val folders = listOf(folder("1"), folder("2"), folder("3"), folder("4"))
        val members = mapOf("1" to setOf("a", "b", "c"), "2" to setOf("c", "d"), "3" to setOf("d", "f"), "4" to setOf("c"))
        // 1 already has the X pair, 3 is under 30 days apart, 4 has one entry.
        assertEquals(listOf(Triple("c", "d", "2"), Triple("a", "b", null)), ids(ThenAndNow.pairs(list, folders, members)))
    }

    @Test fun twoFoldersWithTheSameEntriesGiveOnePair() {
        val list = listOf(e("a", "X", 400), e("b", "Y", 1))
        val both = mapOf("1" to setOf("a", "b"), "2" to setOf("a", "b"))
        assertEquals(1, ThenAndNow.pairs(list, listOf(folder("1"), folder("2")), both).size)
    }
}
