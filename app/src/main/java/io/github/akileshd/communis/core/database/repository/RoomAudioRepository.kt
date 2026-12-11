package io.github.akileshd.communis.core.database.repository

import androidx.room.withTransaction
import io.github.akileshd.communis.core.common.IdGenerator
import io.github.akileshd.communis.core.database.CommunisDatabase
import io.github.akileshd.communis.core.database.entity.AudioRefEntity
import io.github.akileshd.communis.core.database.entity.VoiceMarkerEntity
import io.github.akileshd.communis.core.database.toDomain
import io.github.akileshd.communis.domain.model.AudioRef
import io.github.akileshd.communis.domain.model.NewAudioRef
import io.github.akileshd.communis.domain.model.NewMarker
import io.github.akileshd.communis.domain.model.VoiceMarker
import io.github.akileshd.communis.domain.model.VoiceNote
import io.github.akileshd.communis.domain.repository.AudioRepository
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

class RoomAudioRepository @Inject constructor(
    private val db: CommunisDatabase,
    private val clock: Clock,
    private val ids: IdGenerator,
) : AudioRepository {
    private val audio = db.audioDao()
    private val entries = db.entryDao()
    private val indexing = AudioIndexing(audio)

    override suspend fun add(audio: NewAudioRef, markers: List<NewMarker>): AudioRef = db.withTransaction {
        val now = clock.instant()
        val entity = AudioRefEntity(
            id = ids.newId(),
            mimeType = audio.mimeType,
            byteSize = audio.byteSize,
            durationMs = audio.durationMs,
            waveform = ByteArray(audio.waveform.size) { audio.waveform[it].coerceIn(0, MAX_AMPLITUDE).toByte() },
            source = audio.source,
            createdAt = now,
        )
        this.audio.insert(entity)
        if (markers.isNotEmpty()) {
            this.audio.insertMarkers(
                markers.map {
                    VoiceMarkerEntity(ids.newId(), entity.id, it.positionMs.coerceIn(0, audio.durationMs), VoiceMarker.cleanLabel(it.label), now)
                },
            )
        }
        entity.toDomain()
    }

    override suspend fun get(id: String): AudioRef? = audio.getById(id)?.toDomain()

    override fun observeNotes(ids: List<String>): Flow<Map<String, VoiceNote>> {
        if (ids.isEmpty()) return flowOf(emptyMap())
        return combine(audio.observeByIds(ids), audio.observeMarkers(ids)) { refs, markers ->
            val byAudio = markers.groupBy { it.audioId }
            refs.associate { ref -> ref.id to VoiceNote(ref.toDomain(), byAudio[ref.id].orEmpty().map { it.toDomain() }) }
        }
    }

    override suspend fun addMarker(audioId: String, positionMs: Long, label: String?): VoiceMarker? = db.withTransaction {
        val ref = audio.getById(audioId) ?: return@withTransaction null
        val marker = VoiceMarkerEntity(ids.newId(), audioId, positionMs.coerceIn(0, ref.durationMs), VoiceMarker.cleanLabel(label), clock.instant())
        audio.insertMarker(marker)
        if (marker.label != null) reindexEntriesUsing(audioId)
        marker.toDomain()
    }

    override suspend fun renameMarker(markerId: String, label: String?): Boolean = db.withTransaction {
        val marker = audio.getMarker(markerId) ?: return@withTransaction false
        audio.setMarkerLabel(markerId, VoiceMarker.cleanLabel(label))
        reindexEntriesUsing(marker.audioId)
        true
    }

    override suspend fun deleteMarker(markerId: String): Boolean = db.withTransaction {
        val marker = audio.getMarker(markerId) ?: return@withTransaction false
        audio.deleteMarker(markerId)
        reindexEntriesUsing(marker.audioId)
        true
    }

    /** Labels are part of `bodyPlain` (#125): recompute it for every entry whose body holds this note. */
    private suspend fun reindexEntriesUsing(audioId: String) {
        audio.entryIdsForAudio(audioId).forEach { entryId ->
            val entry = entries.getById(entryId) ?: return@forEach
            val plain = indexing.bodyPlain(entry.body, indexing.knownVoiceIds(entry.body))
            if (plain != entry.bodyPlain) entries.update(entry.copy(bodyPlain = plain))
        }
    }

    override suspend fun deleteIfUnreferenced(id: String): Boolean = audio.deleteIfUnreferenced(id) > 0

    override suspend fun allIds(): Set<String> = audio.allIds().toSet()

    override suspend fun deleteUnreferencedCreatedBefore(before: Instant): List<String> = db.withTransaction {
        val orphans = audio.unreferencedIdsCreatedBefore(before.toEpochMilli())
        orphans.filter { audio.deleteIfUnreferenced(it) > 0 }
    }

    private companion object {
        const val MAX_AMPLITUDE = 255
    }
}
