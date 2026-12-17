package io.github.akileshd.communis.feature.backup

import io.github.akileshd.communis.feature.backup.data.AudioDto
import io.github.akileshd.communis.feature.backup.data.CountsDto
import io.github.akileshd.communis.feature.backup.data.DiaryDto
import io.github.akileshd.communis.feature.backup.data.DraftDto
import io.github.akileshd.communis.feature.backup.data.DrawingDto
import io.github.akileshd.communis.feature.backup.data.EntryDto
import io.github.akileshd.communis.feature.backup.data.FolderDto
import io.github.akileshd.communis.feature.backup.data.ImageDto
import io.github.akileshd.communis.feature.backup.data.JournalDto
import io.github.akileshd.communis.feature.backup.data.ManifestDto
import io.github.akileshd.communis.feature.backup.data.MarkerDto
import io.github.akileshd.communis.feature.backup.data.MembershipDto
import io.github.akileshd.communis.feature.backup.domain.PhoneDiary
import io.github.akileshd.communis.feature.backup.domain.PhoneFolder
import io.github.akileshd.communis.feature.backup.domain.PhoneState

/** Readable fake ids: `id(7)` = `00000000-0000-4000-8000-000000000007`. */
fun id(n: Int): String = "00000000-0000-4000-8000-%012d".format(n)

fun entry(n: Int, body: String = "words", cover: Int? = null, thread: Int? = null) = EntryDto(
    id = id(n), title = "Entry $n", body = body, coverImageId = cover?.let(::id), defaultCoverKey = null, accentColor = null,
    experiencedOn = "2026-01-0${n % 9 + 1}", createdAt = 1_000L + n, updatedAt = 2_000L + n, pinned = false, pinnedAt = null,
    opensOn = null, letterReadAt = null, stamps = null, threadId = thread?.let(::id), favouriteMomentSec = null,
    favouriteMomentNote = null, experience = null, unfinished = false,
)

fun draft(n: Int, entry: Int? = null, link: Int? = null, body: String = "draft") = DraftDto(
    id = id(n), entryId = entry?.let(::id), title = null, body = body, experiencedOn = "2026-02-01", createdAt = 1L, updatedAt = 2L,
    coverImageId = null, coverAccentColor = null, opensOn = null, stamps = null, favouriteMomentSec = null,
    favouriteMomentNote = null, experience = null, unfinished = false, linkToEntryId = link?.let(::id), inComfortPile = false,
)

fun folder(n: Int, name: String, builtIn: String? = null, sort: Int = n) = FolderDto(id(n), name, 5L, sort, builtIn)

fun image(n: Int) = ImageDto(id(n), "DEVICE", 3L)

fun audio(n: Int) = AudioDto(id(n), "RECORDED", 3L, listOf(1, 200, 30))

fun marker(n: Int, audio: Int) = MarkerDto(id(n), id(audio), 1_000L, "the twist", 4L)

fun drawing(n: Int, render: Int, base: Int? = null, strokes: Int = n + 5000) =
    DrawingDto(id(n), base?.let(::id), id(render), 0.75f, id(strokes), 6L, 7L)

fun voice(n: Int) = "[[voice:${id(n)}]]"

fun picture(n: Int) = "[[image:${id(n)}|auto]]"

fun journal(
    entries: List<EntryDto> = emptyList(),
    drafts: List<DraftDto> = emptyList(),
    folders: List<FolderDto> = emptyList(),
    memberships: List<MembershipDto> = emptyList(),
    images: List<ImageDto> = emptyList(),
    audio: List<AudioDto> = emptyList(),
    markers: List<MarkerDto> = emptyList(),
    drawings: List<DrawingDto> = emptyList(),
    diaries: List<DiaryDto> = emptyList(),
) = JournalDto(entries, drafts, folders, memberships, images, audio, markers, drawings, diaries)

fun diary(n: Int, name: String, builtIn: String? = null, sort: Int = n, hidden: Boolean = false) = DiaryDto(id(n), name, 5L, sort, builtIn, hidden)

fun manifestFor(j: JournalDto, formatVersion: Int = 1, schemaVersion: Int = 8) = ManifestDto(
    formatVersion, "1.0", schemaVersion, 9L,
    CountsDto(j.entries.size, j.drafts.size, j.folders.size, j.images.size, j.audio.size, j.markers.size, j.drawings.size, j.diaries.size),
    emptyList(),
)

fun mediaPaths(j: JournalDto): Set<String> =
    (j.images.map { "images/${it.id}" } + j.audio.map { "audio/${it.id}" } + j.drawings.map { "drawings/${it.strokesFile}" }).toSet()

fun phone(
    entries: Set<String> = emptySet(),
    drafts: Set<String> = emptySet(),
    editDrafted: Set<String> = emptySet(),
    folders: List<PhoneFolder> = listOf(PhoneFolder(id(900), "comfort pile", "COMFORT")),
    maxSort: Int = 0,
    images: Set<String> = emptySet(),
    audio: Set<String> = emptySet(),
    markers: Set<String> = emptySet(),
    drawings: Set<String> = emptySet(),
    strokes: Set<String> = emptySet(),
    threads: Map<String, Int> = emptyMap(),
    diaries: List<PhoneDiary> = emptyList(),
) = PhoneState(entries, drafts, editDrafted, folders, maxSort, images, audio, markers, drawings, strokes, threads, diaries, diaries.size - 1)
