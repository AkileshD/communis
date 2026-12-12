package io.github.akileshd.communis.domain.repository

import io.github.akileshd.communis.domain.model.DeleteEntryResult
import io.github.akileshd.communis.domain.model.Entry
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.EntrySort
import io.github.akileshd.communis.domain.model.SearchQuery
import io.github.akileshd.communis.domain.model.SearchResult
import io.github.akileshd.communis.domain.model.UpdateEntryResult
import io.github.akileshd.communis.domain.model.WaitingLetters
import kotlinx.coroutines.flow.Flow

/**
 * Lists never hold letters that haven't opened (DECISIONS.md #160): only [search], [getEntry],
 * [observeEntry] and the letter functions see them.
 */
interface EntryRepository {
    fun observeEntries(sort: EntrySort): Flow<List<Entry>>

    /** Pinned entries, most recently pinned first. */
    fun observePinned(): Flow<List<Entry>>

    /** How many letters wait, and when the next one opens (#160). */
    fun observeWaitingLetters(): Flow<WaitingLetters>

    /** Letters whose date has come, newest first: until opened, and for the rest of the day they were opened. */
    fun observeArrivedLetters(): Flow<List<Entry>>

    /** The user opened letter [id] on or after its date. False if it wasn't such a letter, or already read. */
    suspend fun markLetterRead(id: String): Boolean

    fun observeEntry(id: String): Flow<Entry?>

    fun observeEntriesInFolder(folderId: String, sort: EntrySort): Flow<List<Entry>>

    /**
     * Full-text search over title and body (FTS4). Every word must match, as a prefix.
     * A query with no searchable words yields an empty list.
     */
    fun search(query: String): Flow<List<Entry>>

    /**
     * Search v1 (DECISIONS.md #107): runs [query] (from [SearchQuery.of]) and emits again whenever
     * entries, the index or folder memberships change. Newest "experienced on" first. Drafts never
     * appear. [SearchQuery.Idle], [SearchQuery.InvalidRange] and [SearchQuery.NoTerms] emit an empty list.
     */
    fun search(query: SearchQuery): Flow<List<SearchResult>>

    suspend fun getEntry(id: String): Entry?

    /** Creates the entry; deletes draft [draftId] (if any) in the same transaction. */
    suspend fun create(content: EntryContent, draftId: String? = null): Entry

    /** Updates the entry; deletes draft [draftId] (if any) in the same transaction. */
    suspend fun update(id: String, content: EntryContent, draftId: String? = null): UpdateEntryResult

    /** Returns false if the entry does not exist. */
    suspend fun setPinned(id: String, pinned: Boolean): Boolean

    /** Hard delete (trash vs undo is open, DECISIONS.md open #2). Folder memberships go with it. */
    suspend fun delete(id: String): DeleteEntryResult
}
