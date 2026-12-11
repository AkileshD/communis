package io.github.akileshd.communis.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.akileshd.communis.core.database.entity.DraftImageCrossRef
import io.github.akileshd.communis.core.database.entity.EntryImageCrossRef
import io.github.akileshd.communis.core.database.entity.ImageRefEntity
import io.github.akileshd.communis.core.database.entity.InlineImageRow
import kotlinx.coroutines.flow.Flow

/**
 * An image is in use (DECISIONS.md #139) while a cover (entry or draft), an image cross-ref
 * (entry or draft body) or a drawing (its render or base) names it.
 */
@Dao
interface ImageRefDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(image: ImageRefEntity)

    @Query("SELECT * FROM image_refs WHERE id = :id")
    suspend fun getById(id: String): ImageRefEntity?

    @Query("SELECT id FROM image_refs WHERE id IN (:ids)")
    suspend fun existingIds(ids: List<String>): List<String>

    /** Deletes the ref only if nothing uses it. Returns the number of rows deleted (0 or 1). */
    @Query(
        """
        DELETE FROM image_refs WHERE id = :id
        AND NOT EXISTS (SELECT 1 FROM entries WHERE coverImageId = :id)
        AND NOT EXISTS (SELECT 1 FROM drafts WHERE coverImageId = :id)
        AND NOT EXISTS (SELECT 1 FROM entry_image_cross_ref WHERE imageId = :id)
        AND NOT EXISTS (SELECT 1 FROM draft_image_cross_ref WHERE imageId = :id)
        AND NOT EXISTS (SELECT 1 FROM drawings WHERE baseImageId = :id OR renderImageId = :id)
        """,
    )
    suspend fun deleteIfUnreferenced(id: String): Int

    @Query("SELECT id FROM image_refs")
    suspend fun allIds(): List<String>

    /** Refs nothing uses, created before [beforeMillis] (older than any import still in progress). */
    @Query(
        """
        SELECT id FROM image_refs WHERE createdAt < :beforeMillis
        AND NOT EXISTS (SELECT 1 FROM entries WHERE coverImageId = image_refs.id)
        AND NOT EXISTS (SELECT 1 FROM drafts WHERE coverImageId = image_refs.id)
        AND NOT EXISTS (SELECT 1 FROM entry_image_cross_ref WHERE imageId = image_refs.id)
        AND NOT EXISTS (SELECT 1 FROM draft_image_cross_ref WHERE imageId = image_refs.id)
        AND NOT EXISTS (SELECT 1 FROM drawings WHERE baseImageId = image_refs.id OR renderImageId = image_refs.id)
        """,
    )
    suspend fun unreferencedIdsCreatedBefore(beforeMillis: Long): List<String>

    // --- Body cross-refs (#139): replaced on every entry / draft save ---

    @Query("DELETE FROM entry_image_cross_ref WHERE entryId = :entryId")
    suspend fun clearEntryRefs(entryId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntryRefs(refs: List<EntryImageCrossRef>)

    @Query("SELECT imageId FROM entry_image_cross_ref WHERE entryId = :entryId")
    suspend fun imageIdsForEntry(entryId: String): List<String>

    @Query("DELETE FROM draft_image_cross_ref WHERE draftId = :draftId")
    suspend fun clearDraftRefs(draftId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDraftRefs(refs: List<DraftImageCrossRef>)

    @Query("SELECT imageId FROM draft_image_cross_ref WHERE draftId = :draftId")
    suspend fun imageIdsForDraft(draftId: String): List<String>

    /** Token id → what to show (#136, #142): an image directly, or a drawing's current render. */
    @Query(
        """
        SELECT d.id AS tokenId, r.id AS imageId, r.width AS width, r.height AS height, 1 AS drawing, d.baseImageId AS baseImageId
        FROM drawings d JOIN image_refs r ON r.id = d.renderImageId WHERE d.id IN (:ids)
        UNION ALL
        SELECT i.id AS tokenId, i.id AS imageId, i.width AS width, i.height AS height, 0 AS drawing, NULL AS baseImageId
        FROM image_refs i WHERE i.id IN (:ids)
        """,
    )
    fun observeInline(ids: List<String>): Flow<List<InlineImageRow>>

    @Query(
        """
        SELECT d.id AS tokenId, r.id AS imageId, r.width AS width, r.height AS height, 1 AS drawing, d.baseImageId AS baseImageId
        FROM drawings d JOIN image_refs r ON r.id = d.renderImageId WHERE d.id IN (:ids)
        UNION ALL
        SELECT i.id AS tokenId, i.id AS imageId, i.width AS width, i.height AS height, 0 AS drawing, NULL AS baseImageId
        FROM image_refs i WHERE i.id IN (:ids)
        """,
    )
    suspend fun inline(ids: List<String>): List<InlineImageRow>
}
