package io.github.akileshd.communis.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import io.github.akileshd.communis.core.database.entity.DraftEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DraftDao {
    @Upsert
    suspend fun upsert(draft: DraftEntity)

    @Query("SELECT * FROM drafts WHERE id = :id")
    suspend fun getById(id: String): DraftEntity?

    @Query("SELECT * FROM drafts WHERE entryId = :entryId")
    suspend fun getByEntryId(entryId: String): DraftEntity?

    /** The most recently edited draft (Home's "Keep writing"). */
    @Query("SELECT * FROM drafts ORDER BY updatedAt DESC, id LIMIT 1")
    fun observeLatest(): Flow<DraftEntity?>

    @Query("DELETE FROM drafts WHERE id = :id")
    suspend fun deleteById(id: String): Int
}
