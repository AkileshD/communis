package io.github.akileshd.communis.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.akileshd.communis.core.database.entity.AudioRefEntity
import io.github.akileshd.communis.core.database.entity.DraftEntity
import io.github.akileshd.communis.core.database.entity.DrawingEntity
import io.github.akileshd.communis.core.database.entity.EntryEntity
import io.github.akileshd.communis.core.database.entity.EntryFolderCrossRef
import io.github.akileshd.communis.core.database.entity.FolderEntity
import io.github.akileshd.communis.core.database.entity.ImageRefEntity
import io.github.akileshd.communis.core.database.entity.VoiceMarkerEntity

/** Whole-journal reads and plain inserts for backup export and import (DECISIONS.md #192–#194). */
@Dao
interface BackupDao {
    @Query("SELECT * FROM entries ORDER BY createdAt, id")
    suspend fun entries(): List<EntryEntity>

    @Query("SELECT * FROM drafts ORDER BY createdAt, id")
    suspend fun drafts(): List<DraftEntity>

    @Query("SELECT * FROM folders ORDER BY sortOrder, createdAt, id")
    suspend fun folders(): List<FolderEntity>

    @Query("SELECT * FROM entry_folder_cross_ref ORDER BY entryId, folderId")
    suspend fun memberships(): List<EntryFolderCrossRef>

    @Query("SELECT * FROM image_refs ORDER BY createdAt, id")
    suspend fun images(): List<ImageRefEntity>

    @Query("SELECT * FROM audio_refs ORDER BY createdAt, id")
    suspend fun audio(): List<AudioRefEntity>

    @Query("SELECT * FROM voice_markers ORDER BY audioId, positionMs, id")
    suspend fun markers(): List<VoiceMarkerEntity>

    @Query("SELECT * FROM drawings ORDER BY createdAt, id")
    suspend fun drawings(): List<DrawingEntity>

    @Query("SELECT id FROM entries")
    suspend fun entryIds(): List<String>

    @Query("SELECT id FROM drafts")
    suspend fun draftIds(): List<String>

    @Query("SELECT entryId FROM drafts WHERE entryId IS NOT NULL")
    suspend fun editDraftEntryIds(): List<String>

    @Query("SELECT id FROM image_refs")
    suspend fun imageIds(): List<String>

    @Query("SELECT id FROM audio_refs")
    suspend fun audioIds(): List<String>

    @Query("SELECT id FROM voice_markers")
    suspend fun markerIds(): List<String>

    @Query("SELECT id FROM drawings")
    suspend fun drawingIds(): List<String>

    @Query("SELECT strokesFile FROM drawings")
    suspend fun strokesFiles(): List<String>

    @Query("SELECT threadId, COUNT(*) AS size FROM entries WHERE threadId IS NOT NULL GROUP BY threadId")
    suspend fun threadSizes(): List<ThreadSize>

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM folders")
    suspend fun maxSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertImages(rows: List<ImageRefEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAudio(rows: List<AudioRefEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMarkers(rows: List<VoiceMarkerEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDrawings(rows: List<DrawingEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertFolders(rows: List<FolderEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEntry(row: EntryEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMemberships(rows: List<EntryFolderCrossRef>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDraft(row: DraftEntity)
}

data class ThreadSize(val threadId: String, val size: Int)
