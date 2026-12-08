package io.github.akileshd.communis.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.github.akileshd.communis.core.database.entity.EntryEntity
import java.time.Instant
import kotlinx.coroutines.flow.Flow

@Dao
interface EntryDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entry: EntryEntity)

    @Update
    suspend fun update(entry: EntryEntity): Int

    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun getById(id: String): EntryEntity?

    @Query("SELECT * FROM entries WHERE id = :id")
    fun observeById(id: String): Flow<EntryEntity?>

    @Query("SELECT * FROM entries ORDER BY experiencedOn DESC, createdAt DESC, id")
    fun observeAllByExperiencedOn(): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entries ORDER BY createdAt DESC, id")
    fun observeAllByCreatedAt(): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entries WHERE pinned = 1 ORDER BY pinnedAt DESC, id")
    fun observePinned(): Flow<List<EntryEntity>>

    @Query(
        """
        SELECT entries.* FROM entries
        INNER JOIN entry_folder_cross_ref AS ref ON ref.entryId = entries.id
        WHERE ref.folderId = :folderId
        ORDER BY entries.experiencedOn DESC, entries.createdAt DESC, entries.id
        """,
    )
    fun observeInFolderByExperiencedOn(folderId: String): Flow<List<EntryEntity>>

    @Query(
        """
        SELECT entries.* FROM entries
        INNER JOIN entry_folder_cross_ref AS ref ON ref.entryId = entries.id
        WHERE ref.folderId = :folderId
        ORDER BY entries.createdAt DESC, entries.id
        """,
    )
    fun observeInFolderByCreatedAt(folderId: String): Flow<List<EntryEntity>>

    /** [match] must be a sanitised FTS4 expression (see FtsQuery). */
    @Query(
        """
        SELECT entries.* FROM entries
        INNER JOIN entries_fts ON entries.rowid = entries_fts.rowid
        WHERE entries_fts MATCH :match
        ORDER BY entries.experiencedOn DESC, entries.createdAt DESC, entries.id
        """,
    )
    fun search(match: String): Flow<List<EntryEntity>>

    @Query("UPDATE entries SET pinned = :pinned, pinnedAt = :pinnedAt WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean, pinnedAt: Instant?): Int

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM entries WHERE id = :id)")
    suspend fun exists(id: String): Boolean
}
