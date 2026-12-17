package io.github.akileshd.communis.feature.diary

import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.details.Experience
import io.github.akileshd.communis.domain.details.FavouriteMoment
import io.github.akileshd.communis.domain.details.FixedStamp
import io.github.akileshd.communis.domain.details.Stamp
import io.github.akileshd.communis.domain.model.DiaryRow
import io.github.akileshd.communis.feature.diary.domain.DiaryLayout
import io.github.akileshd.communis.feature.diary.domain.DiaryMark
import io.github.akileshd.communis.feature.diary.domain.DiarySpeech
import io.github.akileshd.communis.feature.diary.domain.MarkWords
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

/** Diary rows (DECISIONS.md #234): months, the marks line, what TalkBack says. */
class DiaryLayoutTest {
    private fun row(id: String, date: String, created: Long = 0, details: EntryDetails = EntryDetails.EMPTY, pinned: Boolean = false, voice: Boolean = false, thread: Boolean = false, comfort: Boolean = false) =
        DiaryRow(id, "T $id", "", null, null, null, LocalDate.parse(date), Instant.ofEpochMilli(created), pinned, details, voice, thread, comfort)

    @Test fun monthsAreNewestFirstAndTheSameDayByLatestWritten() {
        val rows = listOf(
            row("a", "2026-11-30"),
            row("b", "2026-12-01", created = 5),
            row("c", "2026-12-01", created = 9),
            row("d", "2025-12-31"),
            row("e", "2026-01-01"),
        )
        val months = DiaryLayout.months(rows)
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11), YearMonth.of(2026, 1), YearMonth.of(2025, 12)), months.map { it.month })
        assertEquals(listOf("c", "b"), months[0].rows.map { it.id })
        assertEquals(listOf("a"), months[1].rows.map { it.id })
        assertEquals(emptyList<Any>(), DiaryLayout.months(emptyList()))
    }

    private val stamps = listOf(Stamp.Fixed(FixedStamp.CRIED), Stamp.Fixed(FixedStamp.MOVED))
    private val everything = row(
        "x", "2026-12-17", pinned = true, voice = true, thread = true, comfort = true,
        details = EntryDetails(stamps = stamps, experience = Experience.AGAIN, unfinished = true, moment = FavouriteMoment(60)),
    )

    @Test fun marksComeInTheFixedOrder() {
        assertEquals(
            listOf(DiaryMark.Pinned, DiaryMark.Again, DiaryMark.Stamps(stamps), DiaryMark.Unfinished, DiaryMark.Moment, DiaryMark.Voice, DiaryMark.Thread, DiaryMark.Comfort),
            DiaryLayout.marks(everything),
        )
        assertEquals(listOf(DiaryMark.First), DiaryLayout.marks(row("f", "2026-01-01", details = EntryDetails(experience = Experience.FIRST))))
        assertEquals(emptyList<DiaryMark>(), DiaryLayout.marks(row("n", "2026-01-01")))
    }

    @Test fun pastFiveTheLineEndsInACount() {
        val line = DiaryLayout.line(DiaryLayout.marks(everything))
        assertEquals(4, line.shown.size)
        assertEquals(4, line.overflow)
        val five = DiaryLayout.marks(everything).take(5)
        assertEquals(DiaryLayout.line(five).shown, five)
        assertEquals(0, DiaryLayout.line(five).overflow)
        assertEquals(0, DiaryLayout.line(emptyList()).overflow)
    }

    private val words = MarkWords("pinned", "first time", "again", { "stamps $it" }, "and", "unfinished", "favourite moment", "voice note", "in a thread", "in Comfort pile")
    private fun word(s: Stamp) = when (s) {
        is Stamp.Fixed -> if (s.stamp == FixedStamp.CRIED) "Cried" else "Moved me"
        is Stamp.Custom -> s.word
    }

    @Test fun talkBackReadsDateTitleAndEveryMark() {
        val marks = listOf(DiaryMark.Pinned, DiaryMark.Again, DiaryMark.Stamps(stamps), DiaryMark.Unfinished, DiaryMark.Voice)
        assertEquals(
            "17 December, Perfect Days, pinned, again, stamps Cried and Moved me, unfinished, voice note",
            DiarySpeech.describe("17 December", "Perfect Days", marks, words, ::word),
        )
        assertEquals("1 May, Untitled", DiarySpeech.describe("1 May", "Untitled", emptyList(), words, ::word))
        assertEquals("a, b and c", DiarySpeech.joinWords(listOf("a", "b", "c"), words))
        assertEquals("a", DiarySpeech.joinWords(listOf("a"), words))
    }
}
