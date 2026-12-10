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
            snippet(entries_fts, char(2), char(3), '…', 1, $SNIPPET_TOKENS) AS excerpt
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
            entries.pinned AS pinned, NULL AS excerpt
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

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM entries WHERE id = :id)")
    suspend fun exists(id: String): Boolean

    companion object {
        /** Enough plain body for the title fallback (EntryText.MAX_FALLBACK_TITLE) and a one-line excerpt. */
        const val BODY_PREFIX_CHARS = 240

        /** FTS4 snippet length in tokens: about one line on a phone. */
        const val SNIPPET_TOKENS = 12
    }
}
