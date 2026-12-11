package io.github.akileshd.communis.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.github.akileshd.communis.core.database.entity.DrawingEntity

/** Drawings (schema v5, DECISIONS.md #142). Only repositories call this (CLAUDE.md §4). */
@Dao
interface DrawingDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(drawing: DrawingEntity)

    @Update
    suspend fun update(drawing: DrawingEntity): Int

    @Query("SELECT * FROM drawings WHERE id = :id")
    suspend fun getById(id: String): DrawingEntity?

    @Query("SELECT * FROM drawings WHERE id IN (:ids)")
    suspend fun byIds(ids: List<String>): List<DrawingEntity>

    @Query("SELECT * FROM drawings WHERE renderImageId IN (:imageIds)")
    suspend fun byRenderIds(imageIds: List<String>): List<DrawingEntity>

    @Query("SELECT * FROM drawings WHERE renderImageId = :imageId")
    suspend fun byRenderId(imageId: String): DrawingEntity?

    /** Deletes the drawing only if no cover and no body cross-ref names its render. Returns 0 or 1. */
    @Query(
        """
        DELETE FROM drawings WHERE id = :id
        AND NOT EXISTS (SELECT 1 FROM entries e WHERE e.coverImageId = drawings.renderImageId)
        AND NOT EXISTS (SELECT 1 FROM drafts d WHERE d.coverImageId = drawings.renderImageId)
        AND NOT EXISTS (SELECT 1 FROM entry_image_cross_ref r WHERE r.imageId = drawings.renderImageId)
        AND NOT EXISTS (SELECT 1 FROM draft_image_cross_ref r WHERE r.imageId = drawings.renderImageId)
        """,
    )
    suspend fun deleteIfUnreferenced(id: String): Int

    @Query(
        """
        SELECT * FROM drawings WHERE createdAt < :beforeMillis
        AND NOT EXISTS (SELECT 1 FROM entries e WHERE e.coverImageId = drawings.renderImageId)
        AND NOT EXISTS (SELECT 1 FROM drafts d WHERE d.coverImageId = drawings.renderImageId)
        AND NOT EXISTS (SELECT 1 FROM entry_image_cross_ref r WHERE r.imageId = drawings.renderImageId)
        AND NOT EXISTS (SELECT 1 FROM draft_image_cross_ref r WHERE r.imageId = drawings.renderImageId)
        """,
    )
    suspend fun unreferencedCreatedBefore(beforeMillis: Long): List<DrawingEntity>

    @Query("SELECT strokesFile FROM drawings")
    suspend fun allStrokesFiles(): List<String>

    /** Keeps covers that showed [oldRender] on the drawing after a re-render. */
    @Query("UPDATE entries SET coverImageId = :newRender WHERE coverImageId = :oldRender")
    suspend fun moveEntryCovers(oldRender: String, newRender: String)

    @Query("UPDATE drafts SET coverImageId = :newRender WHERE coverImageId = :oldRender")
    suspend fun moveDraftCovers(oldRender: String, newRender: String)

    @Query("UPDATE entry_image_cross_ref SET imageId = :newRender WHERE imageId = :oldRender")
    suspend fun moveEntryRefs(oldRender: String, newRender: String)

    @Query("UPDATE draft_image_cross_ref SET imageId = :newRender WHERE imageId = :oldRender")
    suspend fun moveDraftRefs(oldRender: String, newRender: String)
}
