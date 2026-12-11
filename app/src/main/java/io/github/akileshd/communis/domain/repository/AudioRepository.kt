package io.github.akileshd.communis.domain.repository

import io.github.akileshd.communis.domain.model.AudioRef
import io.github.akileshd.communis.domain.model.NewAudioRef
import io.github.akileshd.communis.domain.model.NewMarker
import io.github.akileshd.communis.domain.model.VoiceMarker
import io.github.akileshd.communis.domain.model.VoiceNote
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/** Voice notes and their markers (DECISIONS.md #122–#126). */
interface AudioRepository {
    /** Registers an audio file already written to app-private storage, with markers dropped while recording. */
    suspend fun add(audio: NewAudioRef, markers: List<NewMarker> = emptyList()): AudioRef

    suspend fun get(id: String): AudioRef?

    /** The voice notes among [ids] that exist, with their markers; emits again when markers change. */
    fun observeNotes(ids: List<String>): Flow<Map<String, VoiceNote>>

    /** Adds a marker at [positionMs] (clamped to the note's length). Null if the audio is gone. */
    suspend fun addMarker(audioId: String, positionMs: Long, label: String? = null): VoiceMarker?

    /** Sets or clears a label (cleaned by [VoiceMarker.cleanLabel]) and re-indexes the entries using it. */
    suspend fun renameMarker(markerId: String, label: String?): Boolean

    /** Deletes a marker and re-indexes the entries using its note. */
    suspend fun deleteMarker(markerId: String): Boolean

    /** Removes the audio (and its markers) if no entry and no draft names it; true if removed (delete the file). */
    suspend fun deleteIfUnreferenced(id: String): Boolean

    suspend fun allIds(): Set<String>

    /** Removes audio no entry or draft names, created before [before]; returns their ids (delete the files). */
    suspend fun deleteUnreferencedCreatedBefore(before: Instant): List<String>
}
