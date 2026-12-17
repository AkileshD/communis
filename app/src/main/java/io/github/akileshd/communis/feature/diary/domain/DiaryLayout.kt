package io.github.akileshd.communis.feature.diary.domain

import io.github.akileshd.communis.domain.details.Experience
import io.github.akileshd.communis.domain.details.Stamp
import io.github.akileshd.communis.domain.model.DiaryRow
import java.time.YearMonth

/** One mark on a diary row (#234), in the order the line shows them. */
sealed interface DiaryMark {
    data object Pinned : DiaryMark
    data object First : DiaryMark
    data object Again : DiaryMark

    /** All of an entry's stamps: one icon, every word read out. */
    data class Stamps(val stamps: List<Stamp>) : DiaryMark
    data object Unfinished : DiaryMark
    data object Moment : DiaryMark
    data object Voice : DiaryMark
    data object Thread : DiaryMark
    data object Comfort : DiaryMark
}

/** A month band and its rows, newest first. */
data class DiaryMonth<T>(val month: YearMonth, val rows: List<T>)

/** What the marks line draws: at most [shown] icons, then "+[overflow]". */
data class MarksLine(val shown: List<DiaryMark>, val overflow: Int)

object DiaryLayout {
    /** Icons on one row before "+n" (#234): five fit beside the title column at 360 dp. */
    const val MAX_MARK_ICONS = 5

    /**
     * Newest first by the day it was experienced, then the latest written (the DAO's order, kept here
     * too so the screen never depends on it), grouped into calendar months.
     */
    fun months(rows: List<DiaryRow>): List<DiaryMonth<DiaryRow>> =
        rows.sortedWith(compareByDescending<DiaryRow> { it.experiencedOn }.thenByDescending { it.createdAt }.thenBy { it.id })
            .groupBy { YearMonth.from(it.experiencedOn) }
            .map { (month, list) -> DiaryMonth(month, list) }

    /** Pinned · First time/Again · stamps · Unfinished · Favourite moment · Voice note · In a thread · In Comfort pile. */
    fun marks(row: DiaryRow): List<DiaryMark> = buildList {
        if (row.pinned) add(DiaryMark.Pinned)
        when (row.details.experience) {
            Experience.FIRST -> add(DiaryMark.First)
            Experience.AGAIN -> add(DiaryMark.Again)
            null -> Unit
        }
        if (row.details.stamps.isNotEmpty()) add(DiaryMark.Stamps(row.details.stamps))
        if (row.details.unfinished) add(DiaryMark.Unfinished)
        if (row.details.moment != null) add(DiaryMark.Moment)
        if (row.hasVoice) add(DiaryMark.Voice)
        if (row.inThread) add(DiaryMark.Thread)
        if (row.inComfortPile) add(DiaryMark.Comfort)
    }

    fun line(marks: List<DiaryMark>, max: Int = MAX_MARK_ICONS): MarksLine =
        if (marks.size <= max) MarksLine(marks, 0) else MarksLine(marks.take(max - 1), marks.size - (max - 1))
}

/** The words TalkBack uses for a row; the screen fills them from strings.xml. */
data class MarkWords(
    val pinned: String,
    val first: String,
    val again: String,
    /** "stamps %s" */
    val stamps: (String) -> String,
    /** "and", between the last two stamps. */
    val and: String,
    val unfinished: String,
    val moment: String,
    val voice: String,
    val thread: String,
    val comfort: String,
    val separator: String = ", ",
)

object DiarySpeech {
    /** "17 December, Perfect Days, pinned, again, stamps Cried and Moved me, unfinished, voice note" (Role adds "button"). */
    fun describe(date: String, title: String, marks: List<DiaryMark>, words: MarkWords, stampWord: (Stamp) -> String): String =
        (listOf(date, title) + marks.map { m ->
            when (m) {
                DiaryMark.Pinned -> words.pinned
                DiaryMark.First -> words.first
                DiaryMark.Again -> words.again
                is DiaryMark.Stamps -> words.stamps(joinWords(m.stamps.map(stampWord), words))
                DiaryMark.Unfinished -> words.unfinished
                DiaryMark.Moment -> words.moment
                DiaryMark.Voice -> words.voice
                DiaryMark.Thread -> words.thread
                DiaryMark.Comfort -> words.comfort
            }
        }).joinToString(words.separator)

    /** "Cried", "Cried and Moved me", "Cried, Laughed and Moved me". */
    fun joinWords(list: List<String>, words: MarkWords): String = when (list.size) {
        0 -> ""
        1 -> list.single()
        else -> list.dropLast(1).joinToString(words.separator) + " ${words.and} " + list.last()
    }
}
