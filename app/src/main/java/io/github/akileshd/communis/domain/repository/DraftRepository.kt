package io.github.akileshd.communis.domain.repository

import io.github.akileshd.communis.domain.model.Draft
import io.github.akileshd.communis.domain.model.DraftContent
import io.github.akileshd.communis.domain.model.SaveDraftResult
import kotlinx.coroutines.flow.Flow

interface DraftRepository {
    /** Most recently edited draft, or null when there is none. */
    fun observeLatest(): Flow<Draft?>

    suspend fun get(id: String): Draft?

    suspend fun getForEntry(entryId: String): Draft?

    /**
     * Creates or updates draft [id] (a new id when null). An existing draft for the same entry is
     * reused so each entry has at most one. Blank content deletes draft [id] instead.
     */
    suspend fun save(id: String?, content: DraftContent): SaveDraftResult

    /** Returns false if it did not exist. */
    suspend fun discard(id: String): Boolean
}
