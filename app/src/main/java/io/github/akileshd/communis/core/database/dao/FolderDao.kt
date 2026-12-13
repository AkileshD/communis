package io.github.akileshd.communis.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.akileshd.communis.core.database.entity.EntryFolderCrossRef
import io.github.akileshd.communis.core.database.entity.FolderEntity
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(folder: FolderEntity)

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun getById(id: String): FolderEntity?

    /** Built-in folders (the Comfort pile, #171) first, then by sort order. */
    @Query("SELECT * FROM folders ORDER BY (builtIn IS NULL), sortOrder, createdAt, id")
    fun observeAll(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE builtIn = :key")
    suspend fun getBuiltIn(key: String): FolderEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM entry_folder_cross_ref AS ref INNER JOIN folders ON folders.id = ref.folderId WHERE ref.entryId = :entryId AND folders.builtIn = :key)")
    fun observeInBuiltIn(entryId: String, key: String): Flow<Boolean>

    @Query("SELECT * FROM folders WHERE id = :id")
    fun observeById(id: String): Flow<FolderEntity?>

    /** Entries per folder, without letters that haven't opened (#160); folders with none are absent. */
    @Query(
        """
        SELECT ref.folderId AS folderId, COUNT(*) AS count FROM entry_folder_cross_ref AS ref
        INNER JOIN entries ON entries.id = ref.entryId
        WHERE entries.opensOn IS NULL OR entries.opensOn <= :today
        GROUP BY ref.folderId
        """,
    )
    fun observeCounts(today: LocalDate): Flow<List<FolderCount>>

    @Query("SELECT * FROM entry_folder_cross_ref")
    fun observeAllRefs(): Flow<List<EntryFolderCrossRef>>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM folders")
    suspend fun maxSortOrder(): Int

    @Query("SELECT * FROM folders WHERE nameKey = :nameKey")
    suspend fun getByNameKey(nameKey: String): FolderEntity?

    @Query("UPDATE folders SET name = :name, nameKey = :nameKey WHERE id = :id")
    suspend fun rename(id: String, name: String, nameKey: String): Int

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRef(ref: EntryFolderCrossRef): Long

    @Query("DELETE FROM entry_folder_cross_ref WHERE entryId = :entryId AND folderId = :folderId")
    suspend fun deleteCrossRef(entryId: String, folderId: String): Int

    @Query("SELECT folderId FROM entry_folder_cross_ref WHERE entryId = :entryId")
    fun observeFolderIdsForEntry(entryId: String): Flow<List<String>>
}

/** Row of [FolderDao.observeCounts]. */
data class FolderCount(val folderId: String, val count: Int)
