package io.github.akileshd.communis.domain.repository

import io.github.akileshd.communis.domain.model.Diary
import io.github.akileshd.communis.domain.model.DiaryResult
import io.github.akileshd.communis.domain.model.DiaryRow
import io.github.akileshd.communis.domain.model.DiarySummary
import kotlinx.coroutines.flow.Flow

/** Diaries (#223, #233). Rules: at most 12; built-ins can only be hidden and shown. */
interface DiaryRepository {
    /** Every diary: visible ones first in sort order, then hidden ones in sort order. */
    fun diaries(): Flow<List<Diary>>

    /** Every diary in sort order with its entry count (waiting letters not counted). */
    fun summaries(): Flow<List<DiarySummary>>

    /** How many entries the Diary shows: in a visible diary or in none (Home's row, #240 d, #245). Waiting letters not counted. */
    fun observeVisibleDiaryEntryCount(): Flow<Int>

    /** The rows of one diary (null = Others, the entries without one, #245), newest experienced first, then newest created; waiting letters left out. */
    fun diaryRows(diaryId: String?): Flow<List<DiaryRow>>

    /** Puts [entryId] in [diaryId] (null = no diary). False when the entry or the diary doesn't exist. */
    suspend fun setDiary(entryId: String, diaryId: String?): Boolean

    suspend fun create(name: String): DiaryResult

    suspend fun rename(id: String, name: String): DiaryResult

    /** Its entries leave the diary (they stay in the journal). Built-ins are refused. */
    suspend fun delete(id: String): DiaryResult

    /** Built-ins only; a user diary is refused with [DiaryResult.BuiltIn]'s opposite, [DiaryResult.NotFound]. */
    suspend fun setHidden(id: String, hidden: Boolean): DiaryResult

    /** Sets the order to [ids] (every diary id, in the new order). */
    suspend fun reorder(ids: List<String>)
}
