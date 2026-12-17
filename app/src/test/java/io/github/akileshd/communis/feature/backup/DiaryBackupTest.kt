package io.github.akileshd.communis.feature.backup

import io.github.akileshd.communis.feature.backup.data.ArchiveException
import io.github.akileshd.communis.feature.backup.data.BackupJson
import io.github.akileshd.communis.feature.backup.data.FileDto
import io.github.akileshd.communis.feature.backup.data.JournalDto
import io.github.akileshd.communis.feature.backup.data.ManifestDto
import io.github.akileshd.communis.feature.backup.domain.BackupMerge
import io.github.akileshd.communis.feature.backup.domain.BackupValidation
import io.github.akileshd.communis.feature.backup.domain.PhoneDiary
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** Diaries in the file backup (DECISIONS.md #233): schema 8 carries them, schema 7 is still read. */
class DiaryBackupTest {
    private val phoneBuiltIns = listOf(
        PhoneDiary(id(801), "anime & manga", "ANIME_MANGA"),
        PhoneDiary(id(802), "movies", "MOVIES"),
        PhoneDiary(id(803), "tv", "TV"),
        PhoneDiary(id(804), "books", "BOOKS"),
    )

    private val withDiaries = journal(
        entries = listOf(entry(1).copy(diaryId = id(60)), entry(2).copy(diaryId = id(61)), entry(3).copy(diaryId = id(62)), entry(4)),
        drafts = listOf(draft(5).copy(diaryId = id(62))),
        diaries = listOf(diary(60, "Movies", "MOVIES", sort = 1), diary(61, "games", sort = 4), diary(62, "Podcasts", sort = 5)),
    )

    @Test fun builtInsMatchByKeyAndOwnDiariesByNameIgnoringCase() {
        val phone = phone(diaries = phoneBuiltIns + PhoneDiary(id(805), "games", null))
        val plan = BackupMerge.plan(phone, withDiaries)
        val byId = plan.entries.associate { it.id to it.diaryId }
        assertEquals("built-in Movies maps to the phone's", id(802), byId[id(1)])
        assertEquals("\"games\" matches the phone's own Games", id(805), byId[id(2)])
        assertEquals("Podcasts is new and keeps its id", id(62), byId[id(3)])
        assertNull(byId[id(4)])
        assertEquals(listOf(id(62)), plan.diaries.map { it.id })
        assertEquals("after the phone's", 5, plan.diaries.single().sortOrder)
        assertEquals(id(62), plan.drafts.single().diaryId)
        assertEquals(1, plan.summary.diaries)
        assertEquals(0, plan.summary.entriesOutOfDiary)
    }

    @Test fun pastTwelveDiariesTheirEntriesComeInWithoutOne() {
        val own = (1..8).map { PhoneDiary(id(810 + it), "own $it", null) }
        val plan = BackupMerge.plan(phone(diaries = phoneBuiltIns + own), withDiaries)
        assertEquals("no room for games or Podcasts", emptyList<Any>(), plan.diaries)
        val byId = plan.entries.associate { it.id to it.diaryId }
        assertEquals(id(802), byId[id(1)])
        assertNull(byId[id(2)])
        assertNull(byId[id(3)])
        assertNull(plan.drafts.single().diaryId)
        assertEquals(2, plan.summary.entriesOutOfDiary)
    }

    @Test fun aSchema7FileHasNoDiariesAndStaysOutOfThem() {
        val old = journal(entries = listOf(entry(1)), drafts = listOf(draft(2)))
        val text = v7Json(old)
        val read = BackupValidation.journal(text.toByteArray(), schemaVersion = 7)
        assertEquals(old, read)
        val manifest = v7Manifest(read)
        val (m, _) = BackupValidation.manifest(manifest.toByteArray())
        assertEquals(7, m.schemaVersion)
        BackupValidation.check(m, read, emptySet())
        val plan = BackupMerge.plan(phone(diaries = phoneBuiltIns), read)
        assertEquals(listOf(null), plan.entries.map { it.diaryId })
        assertEquals(0, plan.summary.diaries)
    }

    @Test fun eachSchemaMustCarryExactlyItsFields() {
        val v8 = BackupJson.json.encodeToString(JournalDto.serializer(), withDiaries)
        assertThrows(ArchiveException.Damaged::class.java) { BackupValidation.journal(v8.toByteArray(), schemaVersion = 7) }
        val v7 = v7Json(journal(entries = listOf(entry(1))))
        assertThrows(ArchiveException.Damaged::class.java) { BackupValidation.journal(v7.toByteArray(), schemaVersion = 8) }
        val noDiaryId = v8.replaceFirst("\"diaryId\":\"${id(60)}\",", "").replaceFirst(",\"diaryId\":\"${id(60)}\"", "")
        assertThrows(ArchiveException.Damaged::class.java) { BackupValidation.journal(noDiaryId.toByteArray(), schemaVersion = 8) }
        val v8Manifest = BackupJson.json.encodeToString(ManifestDto.serializer(), manifestFor(withDiaries).copy(schemaVersion = 7, files = files))
        assertThrows(ArchiveException.Damaged::class.java) { BackupValidation.manifest(v8Manifest.toByteArray()) }
    }

    @Test fun diariesAreChecked() {
        BackupValidation.check(manifestFor(withDiaries), withDiaries, emptySet())
        fun damaged(j: JournalDto) = assertThrows(ArchiveException.Damaged::class.java) { BackupValidation.check(manifestFor(j), j, emptySet()) }
        damaged(withDiaries.copy(entries = listOf(entry(1).copy(diaryId = id(99)))))
        damaged(withDiaries.copy(drafts = listOf(draft(5).copy(diaryId = id(99)))))
        damaged(withDiaries.copy(diaries = withDiaries.diaries + diary(63, "MOVIES")))
        damaged(withDiaries.copy(diaries = withDiaries.diaries + diary(63, "Films", "MOVIES")))
        damaged(withDiaries.copy(diaries = withDiaries.diaries + diary(63, "Films", "GAMES")))
        damaged(withDiaries.copy(diaries = withDiaries.diaries + diary(63, "Films", hidden = true)))
        damaged(withDiaries.copy(diaries = withDiaries.diaries + diary(63, " ")))
        damaged(withDiaries.copy(diaries = withDiaries.diaries + diary(63, "x".repeat(31))))
        val many = withDiaries.copy(diaries = (1..13).map { diary(600 + it, "d$it") }, entries = emptyList(), drafts = emptyList())
        assertThrows(ArchiveException.TooLarge::class.java) { BackupValidation.check(manifestFor(many), many, emptySet()) }
    }

    private val files = listOf(FileDto("journal.json", 1, "a".repeat(64)))

    /** What 1.0.0 wrote: no `diaries`, no `diaryId`. */
    private fun v7Json(j: JournalDto): String {
        val tree = BackupJson.json.encodeToJsonElement(JournalDto.serializer(), j) as JsonObject
        fun strip(e: JsonElement) = JsonArray((e as JsonArray).map { JsonObject((it as JsonObject) - "diaryId") })
        val old = JsonObject((tree - "diaries").mapValues { (k, v) -> if (k == "entries" || k == "drafts") strip(v) else v })
        return old.toString()
    }

    private fun v7Manifest(j: JournalDto): String {
        val tree = BackupJson.json.encodeToJsonElement(ManifestDto.serializer(), manifestFor(j, schemaVersion = 7).copy(files = files)) as JsonObject
        return JsonObject(tree.mapValues { (k, v) -> if (k == "counts") JsonObject((v as JsonObject) - "diaries") else v }).toString()
    }
}
