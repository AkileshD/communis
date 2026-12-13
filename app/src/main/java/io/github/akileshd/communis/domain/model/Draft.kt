package io.github.akileshd.communis.domain.model

import io.github.akileshd.communis.domain.details.EntryDetails
import java.time.Instant
import java.time.LocalDate

/** An unfinished entry, autosaved by the editor (DECISIONS.md #61). */
data class Draft(
    val id: String,
    /** Null for a new entry; otherwise the entry these unsaved edits belong to. */
    val entryId: String?,
    val title: String?,
    val body: String,
    val experiencedOn: LocalDate,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** A cover chosen before saving (share, paste, web; DECISIONS.md #111), or null. */
    val cover: DraftCover? = null,
    /** The date of a letter being written (#160). */
    val opensOn: LocalDate? = null,
    /** The marks being set (#166–#170). */
    val details: EntryDetails = EntryDetails.EMPTY,
    /** A new entry's link and Comfort pile choice, applied on save (#167, #175). */
    val relations: NewEntryRelations = NewEntryRelations(),
)

/** An imported image waiting on a draft to become the entry's cover. */
data class DraftCover(val imageId: String, val accentColor: Int?)

/** What the editor autosaves. */
data class DraftContent(
    val entryId: String?,
    val title: String?,
    val body: String,
    val experiencedOn: LocalDate,
    val cover: DraftCover? = null,
    val opensOn: LocalDate? = null,
    val details: EntryDetails = EntryDetails.EMPTY,
    /** Only for a new entry ([entryId] null); a saved entry's links act at once (#175). */
    val relations: NewEntryRelations = NewEntryRelations(),
) {
    /** A draft with no title, no body text, no cover, no mark and no pending relation is never stored (#176 a). */
    val isBlank: Boolean
        get() = title.isNullOrBlank() && body.isBlank() && cover == null && details.isEmpty &&
            relations.linkToEntryId == null && !relations.inComfortPile
}

sealed interface SaveDraftResult {
    data class Saved(val draft: Draft) : SaveDraftResult

    /** The content was blank: nothing stored, and any existing draft [id] was deleted. */
    data object Blank : SaveDraftResult

    /** The draft belongs to an entry that no longer exists. */
    data object EntryNotFound : SaveDraftResult
}
