package io.github.akileshd.communis.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.github.akileshd.communis.core.database.entity.EntryEntity
import io.github.akileshd.communis.core.database.entity.SearchRow
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** Lists leave out letters that haven't opened (`opensOn` after `today`, DECISIONS.md #160); search finds them. */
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

    @Query("SELECT * FROM entries WHERE (opensOn IS NULL OR opensOn <= :today) ORDER BY experiencedOn DESC, createdAt DESC, id")
    fun observeAllByExperiencedOn(today: LocalDate): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entries WHERE (opensOn IS NULL OR opensOn <= :today) ORDER BY createdAt DESC, id")
    fun observeAllByCreatedAt(today: LocalDate): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entries WHERE pinned = 1 AND (opensOn IS NULL OR opensOn <= :today) ORDER BY pinnedAt DESC, id")
    fun observePinned(today: LocalDate): Flow<List<EntryEntity>>

    @Query(
        """
        SELECT entries.* FROM entries
        INNER JOIN entry_folder_cross_ref AS ref ON ref.entryId = entries.id
        WHERE ref.folderId = :folderId AND (entries.opensOn IS NULL OR entries.opensOn <= :today)
        ORDER BY entries.experiencedOn DESC, entries.createdAt DESC, entries.id
        """,
    )
    fun observeInFolderByExperiencedOn(folderId: String, today: LocalDate): Flow<List<EntryEntity>>

    @Query(
        """
        SELECT entries.* FROM entries
        INNER JOIN entry_folder_cross_ref AS ref ON ref.entryId = entries.id
        WHERE ref.folderId = :folderId AND (entries.opensOn IS NULL OR entries.opensOn <= :today)
        ORDER BY entries.createdAt DESC, entries.id
        """,
    )
    fun observeInFolderByCreatedAt(folderId: String, today: LocalDate): Flow<List<EntryEntity>>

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

    /**
     * Search v1 with text (DECISIONS.md #107). [match] must be a sanitised FTS4 expression
     * (FtsQuery). Every filter is a nullable/flag bind, so this one static statement serves every
     * combination. The excerpt is an FTS4 snippet of `bodyPlain` (column 1) with matches wrapped in
     * U+0002 / U+0003 (SearchExcerpt), at most [SNIPPET_TOKENS] tokens.
     */
    @Query(
        """
        SELECT entries.id AS id, entries.title AS title,
            substr(entries.bodyPlain, 1, $BODY_PREFIX_CHARS) AS bodyPrefix,
            entries.coverImageId AS coverImageId, entries.defaultCoverKey AS defaultCoverKey,
            entries.accentColor AS accentColor, entries.experiencedOn AS experiencedOn,
            entries.pinned AS pinned,
            snippet(entries_fts, char(2), char(3), '…', 1, $SNIPPET_TOKENS) AS excerpt, entries.opensOn AS opensOn,
            entries.unfinished AS unfinished
        FROM entries
        INNER JOIN entries_fts ON entries.rowid = entries_fts.rowid
        WHERE entries_fts MATCH :match
            AND (:from IS NULL OR entries.experiencedOn >= :from)
            AND (:to IS NULL OR entries.experiencedOn <= :to)
            AND (:folderId IS NULL OR entries.id IN
                (SELECT entryId FROM entry_folder_cross_ref WHERE folderId = :folderId))
            AND (:pinnedOnly = 0 OR entries.pinned = 1)
            AND (:hasPhoto = 0 OR entries.coverImageId IS NOT NULL)
        ORDER BY entries.experiencedOn DESC, entries.createdAt DESC, entries.id
        """,
    )
    fun searchWithText(
        match: String,
        from: LocalDate?,
        to: LocalDate?,
        folderId: String?,
        pinnedOnly: Boolean,
        hasPhoto: Boolean,
    ): Flow<List<SearchRow>>

    /** Search v1 with filters only (no text): same filters and order, no excerpt. */
    @Query(
        """
        SELECT entries.id AS id, entries.title AS title,
            substr(entries.bodyPlain, 1, $BODY_PREFIX_CHARS) AS bodyPrefix,
            entries.coverImageId AS coverImageId, entries.defaultCoverKey AS defaultCoverKey,
            entries.accentColor AS accentColor, entries.experiencedOn AS experiencedOn,
            entries.pinned AS pinned, NULL AS excerpt, entries.opensOn AS opensOn, entries.unfinished AS unfinished
        FROM entries
        WHERE (:from IS NULL OR entries.experiencedOn >= :from)
            AND (:to IS NULL OR entries.experiencedOn <= :to)
            AND (:folderId IS NULL OR entries.id IN
                (SELECT entryId FROM entry_folder_cross_ref WHERE folderId = :folderId))
            AND (:pinnedOnly = 0 OR entries.pinned = 1)
            AND (:hasPhoto = 0 OR entries.coverImageId IS NOT NULL)
        ORDER BY entries.experiencedOn DESC, entries.createdAt DESC, entries.id
        """,
    )
    fun searchFiltersOnly(
        from: LocalDate?,
        to: LocalDate?,
        folderId: String?,
        pinnedOnly: Boolean,
        hasPhoto: Boolean,
    ): Flow<List<SearchRow>>

    @Query("UPDATE entries SET pinned = :pinned, pinnedAt = :pinnedAt WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean, pinnedAt: Instant?): Int

    // --- Letters to later (#160) ---

    @Query("SELECT COUNT(*) AS count, MIN(opensOn) AS next FROM entries WHERE opensOn > :today")
    fun observeWaitingLetters(today: LocalDate): Flow<WaitingLettersRow>

    /** Letters whose date has come, until they were opened on an earlier day than [startOfToday]. */
    @Query(
        """
        SELECT * FROM entries WHERE opensOn IS NOT NULL AND opensOn <= :today
            AND (letterReadAt IS NULL OR letterReadAt >= :startOfToday)
        ORDER BY opensOn DESC, createdAt DESC, id
        """,
    )
    fun observeArrivedLetters(today: LocalDate, startOfToday: Instant): Flow<List<EntryEntity>>

    @Query("UPDATE entries SET letterReadAt = :at WHERE id = :id AND letterReadAt IS NULL AND opensOn IS NOT NULL AND opensOn <= :today")
    suspend fun markLetterRead(id: String, at: Instant, today: LocalDate): Int

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun deleteById(id: String): Int

    // --- Details row (#166–#170, #174) ---

    @Query(
        """
        UPDATE entries SET stamps = :stamps, experience = :experience, unfinished = :unfinished,
            favouriteMomentSec = :momentSec, favouriteMomentNote = :momentNote, detailsPlain = :detailsPlain,
            diaryId = :diaryId, updatedAt = :updatedAt
        WHERE id = :id
        """,
    )
    suspend fun setDetails(
        id: String,
        stamps: String?,
        experience: String?,
        unfinished: Boolean,
        momentSec: Int?,
        momentNote: String?,
        detailsPlain: String?,
        diaryId: String?,
        updatedAt: Instant,
    ): Int

    /** Encoded stamp lists that hold an own word, newest edit first (suggestions, #166). */
    @Query("SELECT stamps FROM entries WHERE stamps LIKE '%c:%' ORDER BY updatedAt DESC, id LIMIT $STAMP_LISTS")
    fun observeOwnStampLists(): Flow<List<String>>

    // --- Threads (#167) ---

    @Query("SELECT threadId FROM entries WHERE id = :id")
    fun observeThreadIdOf(id: String): Flow<String?>

    /** The thread ids of [ids] and of every member of their threads: the input of ThreadRules. */
    @Query(
        """
        SELECT id, threadId FROM entries WHERE id IN (:ids)
            OR threadId IN (SELECT threadId FROM entries WHERE id IN (:ids) AND threadId IS NOT NULL)
        """,
    )
    suspend fun threadState(ids: List<String>): List<ThreadStateRow>

    @Query("UPDATE entries SET threadId = :threadId WHERE id = :id")
    suspend fun setThreadId(id: String, threadId: String?): Int

    /** One thread, oldest experienced first; letters still waiting are left out, except [entryId] itself (#176 e). */
    @Query(
        """
        SELECT id, title, substr(bodyPlain, 1, $BODY_PREFIX_CHARS) AS bodyPrefix, coverImageId, defaultCoverKey,
            accentColor, experiencedOn
        FROM entries
        WHERE threadId = :threadId AND (id = :entryId OR opensOn IS NULL OR opensOn <= :today)
        ORDER BY experiencedOn, createdAt, id
        """,
    )
    fun observeThread(threadId: String, entryId: String, today: LocalDate): Flow<List<ThreadRow>>

    @Query("SELECT EXISTS(SELECT 1 FROM entries WHERE id = :id)")
    suspend fun exists(id: String): Boolean

    companion object {
        /** Enough plain body for the title fallback (EntryText.MAX_FALLBACK_TITLE) and a one-line excerpt. */
        const val BODY_PREFIX_CHARS = 240

        /** FTS4 snippet length in tokens: about one line on a phone. */
        const val SNIPPET_TOKENS = 12

        /** How many recent stamp lists the suggestions look at. */
        const val STAMP_LISTS = 200
    }
}

/** Row of [EntryDao.observeWaitingLetters]. */
data class WaitingLettersRow(val count: Int, val next: LocalDate?)

/** Row of [EntryDao.threadState]. */
data class ThreadStateRow(val id: String, val threadId: String?)

/** Row of [EntryDao.observeThread]. */
data class ThreadRow(
    val id: String,
    val title: String?,
    val bodyPrefix: String,
    val coverImageId: String?,
    val defaultCoverKey: String?,
    val accentColor: Int?,
    val experiencedOn: LocalDate,
)
