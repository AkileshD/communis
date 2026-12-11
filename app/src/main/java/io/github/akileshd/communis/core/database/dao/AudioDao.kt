package io.github.akileshd.communis.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.akileshd.communis.core.database.entity.AudioRefEntity
import io.github.akileshd.communis.core.database.entity.DraftAudioCrossRef
import io.github.akileshd.communis.core.database.entity.EntryAudioCrossRef
import io.github.akileshd.communis.core.database.entity.VoiceMarkerEntity
import kotlinx.coroutines.flow.Flow

/** Voice notes (schema v4). Only repositories call this (CLAUDE.md §4). */
@Dao
interface AudioDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(audio: AudioRefEntity)

    @Query("SELECT * FROM audio_refs WHERE id = :id")
    suspend fun getById(id: String): AudioRefEntity?

    @Query("SELECT id FROM audio_refs WHERE id IN (:ids)")
    suspend fun existingIds(ids: List<String>): List<String>

    @Query("SELECT * FROM audio_refs WHERE id IN (:ids)")
    fun observeByIds(ids: List<String>): Flow<List<AudioRefEntity>>

    @Query("SELECT * FROM voice_markers WHERE audioId IN (:ids) ORDER BY positionMs, createdAt, id")
    fun observeMarkers(ids: List<String>): Flow<List<VoiceMarkerEntity>>

    @Query("SELECT * FROM voice_markers WHERE audioId IN (:ids) ORDER BY positionMs, createdAt, id")
    suspend fun markersFor(ids: List<String>): List<VoiceMarkerEntity>

    @Query("SELECT * FROM voice_markers WHERE id = :id")
    suspend fun getMarker(id: String): VoiceMarkerEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMarker(marker: VoiceMarkerEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMarkers(markers: List<VoiceMarkerEntity>)

    @Query("UPDATE voice_markers SET label = :label WHERE id = :id")
    suspend fun setMarkerLabel(id: String, label: String?): Int

    @Query("DELETE FROM voice_markers WHERE id = :id")
    suspend fun deleteMarker(id: String): Int

    // --- Cross-refs (#126): replaced on every entry / draft save ---

    @Query("DELETE FROM entry_audio_cross_ref WHERE entryId = :entryId")
    suspend fun clearEntryRefs(entryId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntryRefs(refs: List<EntryAudioCrossRef>)

    @Query("SELECT audioId FROM entry_audio_cross_ref WHERE entryId = :entryId")
    suspend fun audioIdsForEntry(entryId: String): List<String>

    @Query("SELECT entryId FROM entry_audio_cross_ref WHERE audioId = :audioId")
    suspend fun entryIdsForAudio(audioId: String): List<String>

    @Query("DELETE FROM draft_audio_cross_ref WHERE draftId = :draftId")
    suspend fun clearDraftRefs(draftId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDraftRefs(refs: List<DraftAudioCrossRef>)

    @Query("SELECT audioId FROM draft_audio_cross_ref WHERE draftId = :draftId")
    suspend fun audioIdsForDraft(draftId: String): List<String>

    /** Deletes the audio (and its markers) only if no entry and no draft names it. Returns 0 or 1. */
    @Query(
        """
        DELETE FROM audio_refs WHERE id = :id
        AND NOT EXISTS (SELECT 1 FROM entry_audio_cross_ref WHERE audioId = :id)
        AND NOT EXISTS (SELECT 1 FROM draft_audio_cross_ref WHERE audioId = :id)
        """,
    )
    suspend fun deleteIfUnreferenced(id: String): Int

    @Query("SELECT id FROM audio_refs")
    suspend fun allIds(): List<String>

    /** Audio no entry or draft names, created before [beforeMillis] (older than any recording or import in progress). */
    @Query(
        """
        SELECT id FROM audio_refs WHERE createdAt < :beforeMillis
        AND NOT EXISTS (SELECT 1 FROM entry_audio_cross_ref WHERE audioId = audio_refs.id)
        AND NOT EXISTS (SELECT 1 FROM draft_audio_cross_ref WHERE audioId = audio_refs.id)
        """,
    )
    suspend fun unreferencedIdsCreatedBefore(beforeMillis: Long): List<String>
}
