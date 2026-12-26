package io.github.akileshd.communis.feature.editor.details

import androidx.compose.runtime.Immutable
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.domain.details.DetailsSummary
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.details.Experience
import io.github.akileshd.communis.domain.details.FavouriteMoment
import io.github.akileshd.communis.domain.details.MomentTime
import io.github.akileshd.communis.domain.details.Stamp
import io.github.akileshd.communis.domain.details.Stamps
import io.github.akileshd.communis.domain.model.NewEntryRelations
import java.time.LocalDate

/** A diary the Details row offers (#233): visible ones, plus the entry's own if it is hidden. */
@Immutable
data class DiaryChoiceUi(val id: String, val name: String, val hidden: Boolean = false)

/** The entry the Details row shows as linked (#167), with the size of the thread it is in. */
@Immutable
data class LinkedEntryUi(val id: String, val title: String?, val cover: CoverUi, val threadSize: Int)

/** One row of the link sheet. */
@Immutable
data class LinkRowUi(val id: String, val title: String?, val experiencedOn: LocalDate, val cover: CoverUi)

/** The link sheet (DESIGN.md → Link sheet): a title search, else the 10 most recent entries. */
@Immutable
data class LinkSheetUi(
    val query: String = "",
    val rows: List<LinkRowUi> = emptyList(),
    val loaded: Boolean = false,
) {
    val showsRecent: Boolean get() = query.isBlank()
}

/**
 * The editor's Details row (#172). [details] is what autosaves; [momentText] and [momentNote]
 * are the fields as typed (an invalid time keeps the last valid moment, #177 a). [relations]
 * belongs to a new entry's draft only; a saved entry's link and Comfort pile act at once (#175).
 */
@Immutable
data class DetailsUi(
    val expanded: Boolean = false,
    val details: EntryDetails = EntryDetails.EMPTY,
    val ownWord: String = "",
    /** Every earlier own word, newest first, as the repository gives them. */
    val ownWords: List<String> = emptyList(),
    /** Those not on this entry, at most 8 (#166). */
    val suggestions: List<String> = emptyList(),
    /** The last tap asked for a 6th stamp: "Up to 5 stamps". */
    val stampsFull: Boolean = false,
    val momentText: String = "",
    val momentNote: String = "",
    val relations: NewEntryRelations = NewEntryRelations(),
    val linked: LinkedEntryUi? = null,
    val inComfortPile: Boolean = false,
    val linkSheet: LinkSheetUi? = null,
    /** Editing a saved entry: links act at once, and one already in a thread can link again to merge (#167, #177 g). */
    val savedEntry: Boolean = false,
    /** Every diary, hidden ones included (#233); [diaryChoices] picks what is offered. */
    val diaries: List<DiaryChoiceUi> = emptyList(),
) {
    /** Visible diaries, and the entry's own if it is hidden ("Books (hidden)"). */
    val diaryChoices: List<DiaryChoiceUi> get() = diaries.filter { !it.hidden || it.id == details.diaryId }

    /** The name the summary starts with; null when the entry is in no diary (or its diary is gone). */
    val diaryName: String? get() = diaries.firstOrNull { it.id == details.diaryId }?.name

    /** "Link to an entry" shows when nothing is linked, or always for a saved entry (to merge threads). */
    val canLink: Boolean get() = linked == null || savedEntry

    val momentInvalid: Boolean get() = MomentTime.parse(momentText) == MomentTime.Parsed.Invalid

    /**
     * The time's error shows once the field is left, so "1:1" on the way to "1:12:40" isn't
     * flagged; a character no time can contain (a letter) shows it at once (#177 a).
     */
    fun momentErrorVisible(timeFocused: Boolean): Boolean =
        momentInvalid && (!timeFocused || momentText.any { !it.isDigit() && it != ':' && !it.isWhitespace() })

    /** The note is kept only with a time. */
    val canNote: Boolean get() = details.moment != null

    val summary: List<DetailsSummary.Part> get() = DetailsSummary.parts(details, linked != null, inComfortPile, diaryName)

    /** Diary (#233): one at most; null is Others (#245). */
    fun withDiary(id: String?): DetailsUi = copy(details = details.copy(diaryId = id), stampsFull = false)

    // --- Pure edits (the ViewModel autosaves when [details] or [relations] changes) ---

    fun toggle(stamp: Stamp): DetailsUi = applyAdd(Stamps.toggle(details.stamps, stamp))

    /** The own-word field's Add (the keyboard's Done): an empty or broken word does nothing. */
    fun addOwnWord(): DetailsUi {
        val stamp = Stamps.own(ownWord) ?: return copy(ownWord = "")
        return when (val r = Stamps.add(details.stamps, stamp)) {
            is Stamps.AddResult.Added -> copy(details = details.copy(stamps = r.stamps), ownWord = "", stampsFull = false).withSuggestions()
            Stamps.AddResult.Duplicate -> copy(ownWord = "", stampsFull = false)
            Stamps.AddResult.Full -> copy(stampsFull = true)
        }
    }

    fun addSuggestion(word: String): DetailsUi {
        val stamp = Stamps.own(word) ?: return this
        return applyAdd(Stamps.add(details.stamps, stamp))
    }

    /** At most [Stamps.MAX_WORD] characters can be typed. */
    fun withOwnWord(text: String): DetailsUi =
        if (text.codePointCount(0, text.length) > Stamps.MAX_WORD) this else copy(ownWord = text)

    fun withExperience(experience: Experience?): DetailsUi = copy(details = details.copy(experience = experience), stampsFull = false)

    fun withUnfinished(on: Boolean): DetailsUi = copy(details = details.copy(unfinished = on), stampsFull = false)

    fun withMomentText(text: String): DetailsUi = copy(momentText = text).withMoment()

    fun withMomentNote(text: String): DetailsUi =
        if (text.codePointCount(0, text.length) > MomentTime.MAX_NOTE) this else copy(momentNote = text).withMoment()

    /** Suggestions are the earlier words not already on this entry. */
    fun withOwnWords(words: List<String>): DetailsUi = copy(ownWords = words).withSuggestions()

    private fun withSuggestions(): DetailsUi = copy(
        suggestions = ownWords.asSequence()
            .filter { word -> Stamps.own(word)?.let { it is Stamp.Custom && !Stamps.contains(details.stamps, it) } == true }
            .take(Stamps.MAX_SUGGESTIONS).toList(),
    )

    private fun applyAdd(r: Stamps.AddResult): DetailsUi = when (r) {
        is Stamps.AddResult.Added -> copy(details = details.copy(stamps = r.stamps), stampsFull = false).withSuggestions()
        Stamps.AddResult.Duplicate -> copy(stampsFull = false)
        Stamps.AddResult.Full -> copy(stampsFull = true)
    }

    private fun withMoment(): DetailsUi = when (val parsed = MomentTime.parse(momentText)) {
        MomentTime.Parsed.Empty -> copy(details = details.copy(moment = null))
        is MomentTime.Parsed.Valid -> copy(details = details.copy(moment = FavouriteMoment(parsed.seconds, MomentTime.cleanNote(momentNote))))
        // Keeps the last valid moment; the field shows the error (#177 a).
        MomentTime.Parsed.Invalid -> this
    }

    companion object {
        /** The row as the editor opens it: collapsed (#172), fields filled from what is stored. */
        fun of(details: EntryDetails, relations: NewEntryRelations = NewEntryRelations(), savedEntry: Boolean = false): DetailsUi = DetailsUi(
            details = details,
            momentText = details.moment?.let { MomentTime.format(it.seconds) }.orEmpty(),
            momentNote = details.moment?.note.orEmpty(),
            relations = relations,
            inComfortPile = relations.inComfortPile,
            savedEntry = savedEntry,
        )
    }
}
