package io.github.akileshd.communis.domain.model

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
)

/** What the editor autosaves. */
data class DraftContent(
    val entryId: String?,
    val title: String?,
    val body: String,
    val experiencedOn: LocalDate,
) {
    /** A draft with no title and no body text is never stored. */
    val isBlank: Boolean get() = title.isNullOrBlank() && body.isBlank()
}

sealed interface SaveDraftResult {
    data class Saved(val draft: Draft) : SaveDraftResult

    /** The content was blank: nothing stored, and any existing draft [id] was deleted. */
    data object Blank : SaveDraftResult

    /** The draft belongs to an entry that no longer exists. */
    data object EntryNotFound : SaveDraftResult
}
