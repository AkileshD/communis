package io.github.akileshd.communis.domain.repository

import io.github.akileshd.communis.domain.model.Folder
import io.github.akileshd.communis.domain.model.FolderSummary
import io.github.akileshd.communis.domain.model.FolderMembershipResult
import io.github.akileshd.communis.domain.model.FolderNameResult
import kotlinx.coroutines.flow.Flow

interface FolderRepository {
    /** Folders by sort order (new folders go last). */
    fun observeFolders(): Flow<List<Folder>>

    /** Folders with their entry counts, same order as [observeFolders]. */
    fun observeFolderSummaries(): Flow<List<FolderSummary>>

    /** Folder id → ids of its entries; folders with none are absent. */
    fun observeMembers(): Flow<Map<String, Set<String>>>

    fun observeFolder(id: String): Flow<Folder?>

    fun observeFolderIdsForEntry(entryId: String): Flow<Set<String>>

    /** Rules in [io.github.akileshd.communis.domain.model.FolderName]. Never returns [FolderNameResult.NotFound]. */
    suspend fun create(name: String): FolderNameResult

    suspend fun rename(id: String, name: String): FolderNameResult

    /** Deletes the folder and its memberships, never the entries. Returns false if it did not exist. */
    suspend fun delete(id: String): Boolean

    /** Idempotent. */
    suspend fun addEntry(entryId: String, folderId: String): FolderMembershipResult

    /** Returns false if the entry was not in the folder. */
    suspend fun removeEntry(entryId: String, folderId: String): Boolean
}
