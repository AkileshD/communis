package io.github.akileshd.communis.feature.backup.domain

import io.github.akileshd.communis.domain.model.FolderName
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.feature.backup.data.AudioDto
import io.github.akileshd.communis.domain.model.DiaryName
import io.github.akileshd.communis.feature.backup.data.DiaryDto
import io.github.akileshd.communis.feature.backup.data.DraftDto
import io.github.akileshd.communis.feature.backup.data.DrawingDto
import io.github.akileshd.communis.feature.backup.data.EntryDto
import io.github.akileshd.communis.feature.backup.data.FolderDto
import io.github.akileshd.communis.feature.backup.data.ImageDto
import io.github.akileshd.communis.feature.backup.data.JournalDto
import io.github.akileshd.communis.feature.backup.data.MarkerDto
import io.github.akileshd.communis.feature.backup.data.MembershipDto

/** What the phone already holds, read in the commit's transaction. */
data class PhoneState(
    val entryIds: Set<String>,
    val draftIds: Set<String>,
    /** Entries that already have an edit draft (at most one per entry). */
    val editDraftEntryIds: Set<String>,
    val folders: List<PhoneFolder>,
    val maxSortOrder: Int,
    val imageIds: Set<String>,
    val audioIds: Set<String>,
    val markerIds: Set<String>,
    val drawingIds: Set<String>,
    val strokesFiles: Set<String>,
    /** Thread id → how many of the phone's entries share it. */
    val threadSizes: Map<String, Int>,
    /** Schema 8 (#233): the phone's diaries, hidden ones included. */
    val diaries: List<PhoneDiary> = emptyList(),
    val maxDiarySortOrder: Int = -1,
)

data class PhoneFolder(val id: String, val nameKey: String, val builtIn: String?)

data class PhoneDiary(val id: String, val nameKey: String, val builtIn: String?)

/** What the summary screen shows, and exactly what the commit adds (#194, #198 e). */
data class MergeSummary(
    val entries: Int,
    val drafts: Int,
    val folders: Int,
    val images: Int,
    val audio: Int,
    val drawings: Int,
    val entriesAlreadyHere: Int,
    /** New diaries added (#233). */
    val diaries: Int = 0,
    /** Added entries whose diary couldn't come in (past 12 diaries, #233): they come in without one. */
    val entriesOutOfDiary: Int = 0,
) {
    val nothingToAdd: Boolean get() = entries == 0 && drafts == 0 && folders == 0 && diaries == 0
}

/** Rows to insert, in the backup's own ids; folder ids already mapped to the phone's where merged. */
data class MergePlan(
    val entries: List<EntryDto>,
    val drafts: List<DraftDto>,
    val folders: List<FolderDto>,
    val memberships: List<MembershipDto>,
    val images: List<ImageDto>,
    val audio: List<AudioDto>,
    val markers: List<MarkerDto>,
    val drawings: List<DrawingDto>,
    val summary: MergeSummary,
    /** New diaries to insert (#233); entries' and drafts' `diaryId`s are already mapped. */
    val diaries: List<DiaryDto> = emptyList(),
)

/**
 * The merge (DECISIONS.md #187, #194): nothing on the phone is changed or removed. Entries whose
 * id is on the phone are skipped; folders merge by name key (the Comfort pile maps to the phone's);
 * threads join by id and a thread of one is cleared; drafts come when new and, for an edit draft,
 * when its entry exists and has no draft; media, drawings and markers only when something added
 * uses them and they aren't on the phone.
 */
object BackupMerge {
    fun plan(phone: PhoneState, backup: JournalDto): MergePlan {
        // Diaries (#233): built-in first, then name key; a match keeps the phone's diary; new ones go
        // after the phone's while 12 diaries hold; past that their entries come in without a diary.
        val diaryMap = HashMap<String, String>()
        val newDiaries = ArrayList<DiaryDto>()
        val phoneByBuiltIn = phone.diaries.filter { it.builtIn != null }.associateBy { it.builtIn }
        val phoneByKey = phone.diaries.associateBy { it.nameKey }
        var diaryCount = phone.diaries.size
        var diarySort = phone.maxDiarySortOrder
        backup.diaries.sortedWith(compareBy({ it.sortOrder }, { it.id })).forEach { d ->
            val key = (DiaryName.validate(d.name) as? DiaryName.Validation.Valid)?.key ?: return@forEach
            val target = d.builtIn?.let { phoneByBuiltIn[it] } ?: phoneByKey[key]
            when {
                target != null -> diaryMap[d.id] = target.id
                d.builtIn == null && diaryCount < DiaryName.MAX_DIARIES -> {
                    diaryCount++
                    diarySort++
                    newDiaries += d.copy(sortOrder = diarySort, hidden = false)
                    diaryMap[d.id] = d.id
                }
            }
        }
        var outOfDiary = 0

        val newEntries = backup.entries.filter { it.id !in phone.entryIds }.map { e ->
            val mapped = e.diaryId?.let { diaryMap[it] }
            if (e.diaryId != null && mapped == null) outOfDiary++
            e.copy(diaryId = mapped)
        }
        val allEntryIds = phone.entryIds + newEntries.map { it.id }
        val editDrafted = phone.editDraftEntryIds.toMutableSet()
        val newDrafts = backup.drafts.filter { d ->
            d.id !in phone.draftIds && (d.entryId == null || (d.entryId in allEntryIds && editDrafted.add(d.entryId)))
        }.map { d ->
            // A link to an entry that is in neither place is dropped quietly (#167).
            if (d.linkToEntryId != null && d.linkToEntryId !in allEntryIds) d.copy(linkToEntryId = null) else d
        }.map { d -> d.copy(diaryId = d.diaryId?.let { diaryMap[it] }) }

        // Threads: same id = same thread; a thread left with one entry is cleared.
        val imported = newEntries.mapNotNull { it.threadId }.groupingBy { it }.eachCount()
        val entries = newEntries.map { e ->
            val t = e.threadId ?: return@map e
            if ((phone.threadSizes[t] ?: 0) + (imported[t] ?: 0) < 2) e.copy(threadId = null) else e
        }

        // Folders: by name key; the backup's Comfort pile maps to the phone's.
        val byKey = phone.folders.associateBy { it.nameKey }
        val phoneComfort = phone.folders.firstOrNull { it.builtIn != null }
        val folderMap = HashMap<String, String>()
        val newFolders = ArrayList<FolderDto>()
        var sort = phone.maxSortOrder
        val newEntryIds = entries.map { it.id }.toSet()
        backup.folders.forEach { f ->
            val key = (FolderName.validate(f.name) as? FolderName.Validation.Valid)?.key ?: return@forEach
            val target = when {
                f.builtIn != null -> phoneComfort
                else -> byKey[key]
            }
            if (target != null) {
                folderMap[f.id] = target.id
            } else if (f.builtIn == null) {
                sort += 1
                newFolders += f.copy(sortOrder = sort)
                folderMap[f.id] = f.id
            }
        }
        val memberships = backup.memberships
            .filter { it.entryId in newEntryIds }
            .mapNotNull { m -> folderMap[m.folderId]?.let { MembershipDto(m.entryId, it) } }
            .distinct()

        // Media: what the added rows use, minus what the phone has.
        val drawingsById = backup.drawings.associateBy { it.id }
        val drawingsByRender = backup.drawings.groupBy { it.renderImageId }
        val wantedImages = LinkedHashSet<String>()
        val wantedAudio = LinkedHashSet<String>()
        val wantedDrawings = LinkedHashSet<String>()
        fun useBody(body: String) {
            wantedAudio += BodyTokens.voiceIds(body)
            BodyTokens.imageIds(body).forEach { id -> if (id in drawingsById) wantedDrawings += id else wantedImages += id }
        }
        fun useCover(id: String?) {
            if (id == null) return
            wantedImages += id
            // A cover drawn on: its drawing comes too, so it stays editable.
            drawingsByRender[id].orEmpty().forEach { wantedDrawings += it.id }
        }
        entries.forEach { useBody(it.body); useCover(it.coverImageId) }
        newDrafts.forEach { useBody(it.body); useCover(it.coverImageId) }
        val drawings = wantedDrawings.mapNotNull { drawingsById[it] }
            .filter { it.id !in phone.drawingIds && it.strokesFile !in phone.strokesFiles }
        drawings.forEach { d -> wantedImages += d.renderImageId; d.baseImageId?.let { wantedImages += it } }
        val images = backup.images.filter { it.id in wantedImages && it.id !in phone.imageIds }
        val audio = backup.audio.filter { it.id in wantedAudio && it.id !in phone.audioIds }
        val audioIds = audio.map { it.id }.toSet()
        val markers = backup.markers.filter { it.audioId in audioIds && it.id !in phone.markerIds }

        val summary = MergeSummary(
            entries = entries.size,
            drafts = newDrafts.size,
            folders = newFolders.size,
            images = images.size,
            audio = audio.size,
            drawings = drawings.size,
            entriesAlreadyHere = backup.entries.size - entries.size,
            diaries = newDiaries.size,
            entriesOutOfDiary = outOfDiary,
        )
        return MergePlan(entries, newDrafts, newFolders, memberships, images, audio, markers, drawings, summary, newDiaries)
    }
}
