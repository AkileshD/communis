package io.github.akileshd.communis.domain.details

import java.util.Locale

/** First time / again (DECISIONS.md #169): stored by name; null = not set. No count. */
enum class Experience { FIRST, AGAIN }

/** A favourite moment (#168): a time in the film or episode, in whole seconds, with an optional note. */
data class FavouriteMoment(val seconds: Int, val note: String? = null)

/**
 * The per-entry marks of the Details row (#166–#170). Everything optional; [EMPTY] when nothing
 * is set. Links (threads) and Comfort pile are relations, not marks, so they live elsewhere.
 */
data class EntryDetails(
    val stamps: List<Stamp> = emptyList(),
    val experience: Experience? = null,
    val unfinished: Boolean = false,
    val moment: FavouriteMoment? = null,
    /**
     * The diary this entry is in (#233), or null. Carried with the marks so drafts, autosave and
     * save hold it like the others (#240 b); never indexed for search.
     */
    val diaryId: String? = null,
) {
    /** Nothing set, the diary included (a draft with only a diary is kept). */
    val isEmpty: Boolean get() = !hasMarks && diaryId == null

    /** Whether any mark is set, not counting the diary. */
    val hasMarks: Boolean get() = stamps.isNotEmpty() || experience != null || unfinished || moment != null

    /**
     * What search indexes for these marks (#174): the stamp words, then the moment's note, one per
     * line; null when there are none. Never part of the word count.
     */
    val indexText: String?
        get() = (stamps.map { it.word } + listOfNotNull(moment?.note)).filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.joinToString("\n")

    companion object {
        val EMPTY = EntryDetails()
    }
}

/**
 * Favourite moment time (#168, #176 g): `m:ss` (minutes 0–5999) or `h:mm:ss` (hours 0–99,
 * minutes 00–59); seconds always two digits and under 60; at most 99:59:59. Pure and tested.
 */
object MomentTime {
    const val MAX_SECONDS = 99 * 3600 + 59 * 60 + 59
    const val MAX_NOTE = 80

    sealed interface Parsed {
        /** Blank input: no moment. */
        data object Empty : Parsed
        data class Valid(val seconds: Int) : Parsed
        data object Invalid : Parsed
    }

    private val short = Regex("""^(\d{1,4}):(\d{2})$""")
    private val long = Regex("""^(\d{1,2}):(\d{2}):(\d{2})$""")

    fun parse(raw: String): Parsed {
        val text = raw.trim()
        if (text.isEmpty()) return Parsed.Empty
        long.matchEntire(text)?.let { m ->
            val (h, mm, ss) = m.destructured
            val minutes = mm.toInt()
            val seconds = ss.toInt()
            if (minutes >= 60 || seconds >= 60) return Parsed.Invalid
            return Parsed.Valid(h.toInt() * 3600 + minutes * 60 + seconds)
        }
        short.matchEntire(text)?.let { m ->
            val (mm, ss) = m.destructured
            val seconds = ss.toInt()
            if (seconds >= 60) return Parsed.Invalid
            val total = mm.toInt() * 60 + seconds
            return if (total > MAX_SECONDS) Parsed.Invalid else Parsed.Valid(total)
        }
        return Parsed.Invalid
    }

    /** `m:ss` under an hour, else `h:mm:ss`. Out-of-range values are clamped. */
    fun format(seconds: Int): String {
        val s = seconds.coerceIn(0, MAX_SECONDS)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h == 0) String.format(Locale.ROOT, "%d:%02d", m, sec) else String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec)
    }

    private val controlOrBreak = Regex("""[\p{Cc}\p{Zl}\p{Zp}]""")
    private val spaces = Regex("""\s+""")

    /** One line, trimmed, at most [MAX_NOTE] code points; null when blank. */
    fun cleanNote(raw: String?): String? {
        val note = raw?.replace(controlOrBreak, " ")?.replace(spaces, " ")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (note.codePointCount(0, note.length) <= MAX_NOTE) return note
        return note.substring(0, note.offsetByCodePoints(0, MAX_NOTE)).trimEnd()
    }
}
