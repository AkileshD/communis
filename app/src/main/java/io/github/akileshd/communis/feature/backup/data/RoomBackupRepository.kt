package io.github.akileshd.communis.feature.backup.data

import androidx.room.withTransaction
import io.github.akileshd.communis.core.database.CommunisDatabase
import io.github.akileshd.communis.core.database.ComfortPile
import io.github.akileshd.communis.core.database.Diaries
import io.github.akileshd.communis.core.database.detailsOf
import io.github.akileshd.communis.core.database.entity.AudioRefEntity
import io.github.akileshd.communis.core.database.entity.DiaryEntity
import io.github.akileshd.communis.core.database.entity.DraftEntity
import io.github.akileshd.communis.core.database.entity.DrawingEntity
import io.github.akileshd.communis.core.database.entity.EntryEntity
import io.github.akileshd.communis.core.database.entity.EntryFolderCrossRef
import io.github.akileshd.communis.core.database.entity.FolderEntity
import io.github.akileshd.communis.core.database.entity.ImageRefEntity
import io.github.akileshd.communis.core.database.entity.VoiceMarkerEntity
import io.github.akileshd.communis.core.database.repository.BodyIndexing
import io.github.akileshd.communis.core.storage.audio.AudioSpec
import io.github.akileshd.communis.domain.model.AudioSource
import io.github.akileshd.communis.domain.model.DiaryName
import io.github.akileshd.communis.domain.model.FolderName
import io.github.akileshd.communis.feature.backup.domain.PhoneDiary
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.feature.backup.domain.BackupMerge
import io.github.akileshd.communis.feature.backup.domain.MergePlan
import io.github.akileshd.communis.feature.backup.domain.MergeSummary
import io.github.akileshd.communis.feature.backup.domain.PhoneFolder
import io.github.akileshd.communis.feature.backup.domain.PhoneState
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** What a media file turned out to be when checked (#193): never taken from the backup's JSON. */
data class ImageFacts(val width: Int, val height: Int, val mimeType: String, val byteSize: Long)
data class AudioFacts(val byteSize: Long, val durationMs: Long)
data class MediaFacts(
    val images: Map<String, ImageFacts>,
    val audio: Map<String, AudioFacts>,
    /** strokesFile → stroke count. */
    val strokes: Map<String, Int>,
)

interface BackupRepository {
    /** Every row of the journal, read in one transaction so they belong together. */
    suspend fun snapshot(): JournalDto

    suspend fun phoneState(): PhoneState

    /**
     * In one transaction: plans the merge against the phone as it is now, calls [place] (which puts
     * the plan's files where they belong), then inserts the plan. Any failure rolls the rows back;
     * the caller removes what [place] put down.
     */
    suspend fun commit(backup: JournalDto, facts: MediaFacts, place: suspend (MergePlan) -> Unit): MergePlan

    /**
     * Replace-restore (#239), in one transaction: deletes every journal row, calls [place], inserts
     * [backup] exactly (ids, built-ins and hidden diaries kept), then the invariants: one Comfort
     * pile, the four built-in diaries, no thread of one. Any failure rolls back.
     */
    suspend fun replaceAll(backup: JournalDto, facts: MediaFacts, place: suspend () -> Unit)
}

/** The only caller of [io.github.akileshd.communis.core.database.dao.BackupDao]. */
class RoomBackupRepository @Inject constructor(private val db: CommunisDatabase) : BackupRepository {
    private val dao = db.backupDao()

    override suspend fun snapshot(): JournalDto = db.withTransaction {
        JournalDto(
            entries = dao.entries().map { it.toDto() },
            drafts = dao.drafts().map { it.toDto() },
            folders = dao.folders().map { FolderDto(it.id, it.name, it.createdAt.toEpochMilli(), it.sortOrder, it.builtIn) },
            memberships = dao.memberships().map { MembershipDto(it.entryId, it.folderId) },
            images = dao.images().map { ImageDto(it.id, it.source.name, it.createdAt.toEpochMilli()) },
            audio = dao.audio().map { a -> AudioDto(a.id, a.source.name, a.createdAt.toEpochMilli(), a.waveform.map { it.toInt() and BYTE }) },
            markers = dao.markers().map { MarkerDto(it.id, it.audioId, it.positionMs, it.label, it.createdAt.toEpochMilli()) },
            drawings = dao.drawings().map {
                DrawingDto(it.id, it.baseImageId, it.renderImageId, it.aspectRatio, it.strokesFile, it.createdAt.toEpochMilli(), it.updatedAt.toEpochMilli())
            },
            diaries = db.diaryDao().all().map { DiaryDto(it.id, it.name, it.createdAt.toEpochMilli(), it.sortOrder, it.builtIn, it.hidden) },
        )
    }

    override suspend fun phoneState(): PhoneState = db.withTransaction { readPhone() }

    private suspend fun readPhone() = PhoneState(
        entryIds = dao.entryIds().toSet(),
        draftIds = dao.draftIds().toSet(),
        editDraftEntryIds = dao.editDraftEntryIds().toSet(),
        folders = dao.folders().map { PhoneFolder(it.id, it.nameKey, it.builtIn) },
        maxSortOrder = dao.maxSortOrder(),
        imageIds = dao.imageIds().toSet(),
        audioIds = dao.audioIds().toSet(),
        markerIds = dao.markerIds().toSet(),
        drawingIds = dao.drawingIds().toSet(),
        strokesFiles = dao.strokesFiles().toSet(),
        threadSizes = dao.threadSizes().associate { it.threadId to it.size },
        diaries = db.diaryDao().all().map { PhoneDiary(it.id, it.nameKey, it.builtIn) },
        maxDiarySortOrder = db.diaryDao().maxSortOrder(),
    )

    override suspend fun commit(backup: JournalDto, facts: MediaFacts, place: suspend (MergePlan) -> Unit): MergePlan = db.withTransaction {
        val plan = BackupMerge.plan(readPhone(), backup)
        place(plan)
        insertRows(plan, facts, exact = false)
        plan
    }

    override suspend fun replaceAll(backup: JournalDto, facts: MediaFacts, place: suspend () -> Unit) = db.withTransaction {
        dao.deleteDrafts()
        dao.deleteEntries()
        dao.deleteDrawings()
        dao.deleteMarkers()
        dao.deleteAudio()
        dao.deleteImages()
        dao.deleteFolders()
        dao.deleteDiaries()
        place()
        val plan = MergePlan(
            backup.entries, backup.drafts, backup.folders, backup.memberships, backup.images, backup.audio, backup.markers, backup.drawings,
            MergeSummary(backup.entries.size, backup.drafts.size, backup.folders.size, backup.images.size, backup.audio.size, backup.drawings.size, 0),
            backup.diaries,
        )
        insertRows(plan, facts, exact = true)
        val sql = db.openHelper.writableDatabase
        ComfortPile.ensure(sql)
        Diaries.ensure(sql)
        dao.clearLoneThreads()
    }

    /** [exact]: built-in folders and diaries, and hidden diaries, are inserted as they are (replace); a merge adds only the user's own. */
    private suspend fun insertRows(plan: MergePlan, facts: MediaFacts, exact: Boolean) {
        val indexing = BodyIndexing(db)
        dao.insertImages(
            plan.images.map { i ->
                val f = facts.images.getValue(i.id)
                ImageRefEntity(i.id, ImageSource.valueOf(i.source), f.width, f.height, f.mimeType, f.byteSize, Instant.ofEpochMilli(i.createdAt))
            },
        )
        dao.insertAudio(
            plan.audio.map { a ->
                val f = facts.audio.getValue(a.id)
                AudioRefEntity(
                    a.id, AudioSpec.MIME, f.byteSize, f.durationMs, ByteArray(a.waveform.size) { a.waveform[it].toByte() },
                    AudioSource.valueOf(a.source), Instant.ofEpochMilli(a.createdAt),
                )
            },
        )
        dao.insertMarkers(plan.markers.map { VoiceMarkerEntity(it.id, it.audioId, it.positionMs, it.label, Instant.ofEpochMilli(it.createdAt)) })
        dao.insertDrawings(
            plan.drawings.map { d ->
                DrawingEntity(
                    d.id, d.baseImageId, d.renderImageId, d.aspectRatio, d.strokesFile, facts.strokes.getValue(d.strokesFile),
                    Instant.ofEpochMilli(d.createdAt), Instant.ofEpochMilli(d.updatedAt),
                )
            },
        )
        plan.diaries.forEach { d ->
            val v = DiaryName.validate(d.name) as DiaryName.Validation.Valid
            db.diaryDao().insert(
                DiaryEntity(
                    d.id, v.name, v.key, builtIn = d.builtIn.takeIf { exact }, hidden = exact && d.hidden, sortOrder = d.sortOrder,
                    createdAt = Instant.ofEpochMilli(d.createdAt),
                ),
            )
        }
        dao.insertFolders(
            plan.folders.map { f ->
                val v = FolderName.validate(f.name) as FolderName.Validation.Valid
                FolderEntity(f.id, v.name, v.key, Instant.ofEpochMilli(f.createdAt), f.sortOrder, builtIn = f.builtIn.takeIf { exact })
            },
        )
        // Derived data is recomputed, never read (#193).
        plan.entries.forEach { e ->
            val owned = indexing.owned(e.body)
            val details = detailsOf(e.stamps, e.experience, e.unfinished, e.favouriteMomentSec, e.favouriteMomentNote, e.diaryId)
            dao.insertEntry(
                EntryEntity(
                    id = e.id, title = e.title, body = e.body, bodyPlain = indexing.bodyPlain(e.body, owned),
                    coverImageId = e.coverImageId, defaultCoverKey = e.defaultCoverKey, accentColor = e.accentColor,
                    experiencedOn = LocalDate.parse(e.experiencedOn), createdAt = Instant.ofEpochMilli(e.createdAt),
                    updatedAt = Instant.ofEpochMilli(e.updatedAt), pinned = e.pinned, pinnedAt = e.pinnedAt?.let(Instant::ofEpochMilli),
                    opensOn = e.opensOn?.let(LocalDate::parse), letterReadAt = e.letterReadAt?.let(Instant::ofEpochMilli),
                    stamps = e.stamps, threadId = e.threadId, favouriteMomentSec = e.favouriteMomentSec,
                    favouriteMomentNote = e.favouriteMomentNote, experience = e.experience, unfinished = e.unfinished,
                    detailsPlain = indexing.detailsPlain(details), diaryId = e.diaryId,
                ),
            )
            indexing.replaceEntryRefs(e.id, owned)
        }
        dao.insertMemberships(plan.memberships.map { EntryFolderCrossRef(it.entryId, it.folderId) })
        plan.drafts.forEach { d ->
            dao.insertDraft(
                DraftEntity(
                    id = d.id, entryId = d.entryId, title = d.title, body = d.body, experiencedOn = LocalDate.parse(d.experiencedOn),
                    createdAt = Instant.ofEpochMilli(d.createdAt), updatedAt = Instant.ofEpochMilli(d.updatedAt),
                    coverImageId = d.coverImageId, coverAccentColor = d.coverAccentColor, opensOn = d.opensOn?.let(LocalDate::parse),
                    stamps = d.stamps, favouriteMomentSec = d.favouriteMomentSec, favouriteMomentNote = d.favouriteMomentNote,
                    experience = d.experience, unfinished = d.unfinished, linkToEntryId = d.linkToEntryId, inComfortPile = d.inComfortPile,
                    diaryId = d.diaryId,
                ),
            )
            indexing.replaceDraftRefs(d.id, indexing.owned(d.body))
        }
    }

    private fun EntryEntity.toDto() = EntryDto(
        id, title, body, coverImageId, defaultCoverKey, accentColor, experiencedOn.toString(), createdAt.toEpochMilli(),
        updatedAt.toEpochMilli(), pinned, pinnedAt?.toEpochMilli(), opensOn?.toString(), letterReadAt?.toEpochMilli(), stamps, threadId,
        favouriteMomentSec, favouriteMomentNote, experience, unfinished, diaryId,
    )

    private fun DraftEntity.toDto() = DraftDto(
        id, entryId, title, body, experiencedOn.toString(), createdAt.toEpochMilli(), updatedAt.toEpochMilli(), coverImageId,
        coverAccentColor, opensOn?.toString(), stamps, favouriteMomentSec, favouriteMomentNote, experience, unfinished, linkToEntryId,
        inComfortPile, diaryId,
    )

    private companion object {
        const val BYTE = 0xFF
    }
}

@dagger.Module
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
abstract class BackupModule {
    @dagger.Binds abstract fun backupRepository(impl: RoomBackupRepository): BackupRepository
}
