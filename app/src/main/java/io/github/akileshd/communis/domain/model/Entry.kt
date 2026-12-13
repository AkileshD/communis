package io.github.akileshd.communis.domain.model

import io.github.akileshd.communis.domain.details.EntryDetails
import java.time.Instant
import java.time.LocalDate

/** A journal entry. See ARCHITECTURE.md -> Data model. */
data class Entry(
    val id: String,
    /** Optional (provisional, DECISIONS.md #19); the UI falls back to the first line of [body]. */
    val title: String?,
    /** Markdown subset (provisional, DECISIONS.md #20). */
    val body: String,
    /** [body] with markup stripped; indexed for full-text search. */
    val bodyPlain: String,
    /** Null means the entry uses its default cover. */
    val coverImageId: String?,
    /** Which bundled default cover was assigned, so it stays stable. */
    val defaultCoverKey: String?,
    /** Entry view gradient colour (ARGB). Source is an open question (DECISIONS.md open #14). */
    val accentColor: Int?,
    /** Local date, no zone. Editable by the user. */
    val experiencedOn: LocalDate,
    /** Audit only; set once. */
    val createdAt: Instant,
    val updatedAt: Instant,
    val pinned: Boolean,
    /** Orders pinned entries; null when not pinned. */
    val pinnedAt: Instant?,
    /** A letter to later (#160): the date it opens; null for an ordinary entry. */
    val opensOn: LocalDate? = null,
    /** When the letter was first opened on or after that date. */
    val letterReadAt: Instant? = null,
    /** The Details row's marks (#166–#170). */
    val details: EntryDetails = EntryDetails.EMPTY,
    /** Entries sharing this id are one thread (#167); null when not linked. */
    val threadId: String? = null,
)

/** The user-editable part of an entry, used to create or update one. */
data class EntryContent(
    val title: String?,
    val body: String,
    val experiencedOn: LocalDate,
    val coverImageId: String? = null,
    val defaultCoverKey: String? = null,
    val accentColor: Int? = null,
    val opensOn: LocalDate? = null,
    /** The Details row's marks (#166–#170). */
    val details: EntryDetails = EntryDetails.EMPTY,
)

/**
 * What a new entry joins on save (#175): a link chosen while it was a draft (made in the same
 * transaction, dropped if [linkToEntryId] is gone) and the In Comfort pile switch.
 */
data class NewEntryRelations(val linkToEntryId: String? = null, val inComfortPile: Boolean = false)

/** One entry of a thread (#167), light: enough for a small cover and a date. */
data class ThreadEntry(
    val id: String,
    val title: String?,
    val bodyPrefix: String,
    val coverImageId: String?,
    val defaultCoverKey: String?,
    val accentColor: Int?,
    val experiencedOn: LocalDate,
)

/**
 * Sort orders for entry lists. Which one Home uses is an open question (DECISIONS.md open #1),
 * so callers must choose explicitly.
 */
enum class EntrySort {
    /** "Experienced on" newest first, then created newest first. */
    EXPERIENCED_ON,

    /** Created newest first. */
    CREATED_AT,
}
