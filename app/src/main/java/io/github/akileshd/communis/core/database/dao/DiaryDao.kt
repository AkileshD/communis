package io.github.akileshd.communis.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.akileshd.communis.core.database.entity.DiaryEntity
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** Diaries (#233). Lists leave out letters that haven't opened (#160). */
@Dao
interface DiaryDao {
    @Query("SELECT * FROM diaries ORDER BY hidden, sortOrder, createdAt, id")
    fun observeAll(): Flow<List<DiaryEntity>>

    @Query("SELECT * FROM diaries ORDER BY sortOrder, createdAt, id")
    suspend fun all(): List<DiaryEntity>

    @Query("SELECT * FROM diaries WHERE id = :id")
    suspend fun getById(id: String): DiaryEntity?

    @Query("SELECT * FROM diaries WHERE nameKey = :key")
    suspend fun getByNameKey(key: String): DiaryEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM diaries WHERE id = :id)")
    suspend fun exists(id: String): Boolean

    @Query("SELECT COUNT(*) FROM diaries")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM diaries")
    suspend fun maxSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(diary: DiaryEntity)

    @Query("UPDATE diaries SET name = :name, nameKey = :key WHERE id = :id")
    suspend fun rename(id: String, name: String, key: String): Int

    @Query("UPDATE diaries SET hidden = :hidden WHERE id = :id AND builtIn IS NOT NULL")
    suspend fun setHidden(id: String, hidden: Boolean): Int

    @Query("UPDATE diaries SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun setSortOrder(id: String, sortOrder: Int): Int

    @Query("DELETE FROM diaries WHERE id = :id AND builtIn IS NULL")
    suspend fun deleteUserDiary(id: String): Int

    @Query(
        """
        SELECT diaryId, COUNT(*) AS count FROM entries
        WHERE diaryId IS NOT NULL AND (opensOn IS NULL OR opensOn <= :today)
        GROUP BY diaryId
        """,
    )
    fun observeCounts(today: LocalDate): Flow<List<DiaryCountRow>>

    /** Home's Diary row (#240 d): one count, nothing loaded. Entries without a diary count: they are in Others (#245). */
    @Query(
        """
        SELECT COUNT(*) FROM entries LEFT JOIN diaries ON diaries.id = entries.diaryId
        WHERE (entries.diaryId IS NULL OR diaries.hidden = 0) AND (entries.opensOn IS NULL OR entries.opensOn <= :today)
        """,
    )
    fun observeVisibleEntryCount(today: LocalDate): Flow<Int>

    /** One diary's rows, or with null the entries without one (#233, #245; `IS` matches NULL): light projections, newest experienced first, then newest created. */
    @Query(
        """
        SELECT e.id, e.title, substr(e.bodyPlain, 1, ${EntryDao.BODY_PREFIX_CHARS}) AS bodyPrefix, e.coverImageId,
            e.defaultCoverKey, e.accentColor, e.experiencedOn, e.createdAt, e.pinned, e.stamps, e.experience, e.unfinished,
            e.favouriteMomentSec, e.favouriteMomentNote,
            EXISTS(SELECT 1 FROM entry_audio_cross_ref a WHERE a.entryId = e.id) AS hasVoice,
            e.threadId IS NOT NULL AS inThread,
            EXISTS(SELECT 1 FROM entry_folder_cross_ref r JOIN folders f ON f.id = r.folderId
                WHERE r.entryId = e.id AND f.builtIn = 'COMFORT') AS inComfortPile
        FROM entries e
        WHERE e.diaryId IS :diaryId AND (e.opensOn IS NULL OR e.opensOn <= :today)
        ORDER BY e.experiencedOn DESC, e.createdAt DESC, e.id
        """,
    )
    fun observeRows(diaryId: String?, today: LocalDate): Flow<List<DiaryRowEntity>>

    @Query("UPDATE entries SET diaryId = :diaryId, updatedAt = :updatedAt WHERE id = :entryId")
    suspend fun setEntryDiary(entryId: String, diaryId: String?, updatedAt: Instant): Int
}

data class DiaryCountRow(val diaryId: String, val count: Int)

/** Row of [DiaryDao.observeRows]. */
data class DiaryRowEntity(
    val id: String,
    val title: String?,
    val bodyPrefix: String,
    val coverImageId: String?,
    val defaultCoverKey: String?,
    val accentColor: Int?,
    val experiencedOn: LocalDate,
    val createdAt: Instant,
    val pinned: Boolean,
    val stamps: String?,
    val experience: String?,
    val unfinished: Boolean,
    val favouriteMomentSec: Int?,
    val favouriteMomentNote: String?,
    val hasVoice: Boolean,
    val inThread: Boolean,
    val inComfortPile: Boolean,
)
