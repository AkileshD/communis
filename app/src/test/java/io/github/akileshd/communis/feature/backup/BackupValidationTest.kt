package io.github.akileshd.communis.feature.backup

import io.github.akileshd.communis.feature.backup.data.ArchiveException
import io.github.akileshd.communis.feature.backup.data.BackupJson
import io.github.akileshd.communis.feature.backup.data.FileDto
import io.github.akileshd.communis.feature.backup.data.JournalDto
import io.github.akileshd.communis.feature.backup.data.ManifestDto
import io.github.akileshd.communis.feature.backup.data.MembershipDto
import io.github.akileshd.communis.feature.backup.domain.BackupValidation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Strict checks of a backup's JSON (DECISIONS.md #192, #196, CLAUDE.md §5). */
class BackupValidationTest {
    private val good = journal(
        entries = listOf(entry(1, body = picture(20), cover = 21, thread = 50), entry(2, thread = 50)),
        drafts = listOf(draft(3, entry = 1)),
        folders = listOf(folder(10, "Films"), folder(11, "Comfort pile", "COMFORT")),
        memberships = listOf(MembershipDto(id(1), id(10))),
        images = listOf(image(20), image(21)),
        audio = listOf(audio(30)),
        markers = listOf(marker(31, 30)),
        drawings = listOf(drawing(40, render = 20)),
    )

    private fun check(j: JournalDto, paths: Set<String> = mediaPaths(j), manifest: ManifestDto = manifestFor(j)) =
        BackupValidation.check(manifest, j, paths)

    private fun damaged(j: JournalDto, paths: Set<String> = mediaPaths(j)) =
        assertThrows(ArchiveException.Damaged::class.java) { check(j, paths) }

    @Test fun aGoodJournalPasses() = check(good)

    @Test fun theJsonRoundTripsAndRefusesUnknownKeys() {
        val text = BackupJson.json.encodeToString(JournalDto.serializer(), good)
        assertEquals(good, BackupValidation.journal(text.toByteArray()))
        val extra = text.replaceFirst("{", "{\"surprise\":1,")
        assertThrows(ArchiveException.Damaged::class.java) { BackupValidation.journal(extra.toByteArray()) }
        assertThrows(ArchiveException.Damaged::class.java) { BackupValidation.journal("not json".toByteArray()) }
        val missing = text.replace("\"memberships\":[", "\"memberz\":[")
        assertThrows(ArchiveException.Damaged::class.java) { BackupValidation.journal(missing.toByteArray()) }
    }

    @Test fun idsMustBeLowerCaseUuidsAndUnique() {
        damaged(good.copy(entries = good.entries + entry(1)))
        damaged(good.copy(entries = listOf(entry(1).copy(id = "../../etc"))))
        damaged(good.copy(entries = listOf(entry(1).copy(id = "ABCDEF00-0000-4000-8000-000000000001"))))
        damaged(good.copy(images = good.images + image(40), drawings = good.drawings))
    }

    @Test fun referencesMustResolveInsideTheFile() {
        damaged(good.copy(entries = listOf(entry(1, cover = 99))))
        damaged(good.copy(markers = listOf(marker(31, 99))))
        damaged(good.copy(drawings = listOf(drawing(40, render = 99))))
        damaged(good.copy(drafts = listOf(draft(3, entry = 99))))
        damaged(good.copy(drafts = listOf(draft(3, entry = 1), draft(4, entry = 1))))
        damaged(good.copy(memberships = listOf(MembershipDto(id(1), id(99)))))
        damaged(good.copy(memberships = good.memberships + good.memberships))
    }

    @Test fun valuesAreChecked() {
        damaged(good.copy(entries = listOf(entry(1).copy(experiencedOn = "yesterday"))))
        damaged(good.copy(entries = listOf(entry(1).copy(experience = "SOMETIMES"))))
        damaged(good.copy(entries = listOf(entry(1).copy(favouriteMomentSec = -1))))
        damaged(good.copy(images = listOf(image(20).copy(source = "INTERNET"), image(21))))
        damaged(good.copy(audio = listOf(audio(30).copy(waveform = listOf(256)))))
        damaged(good.copy(drawings = listOf(drawing(40, render = 20).copy(aspectRatio = Float.NaN))))
        damaged(good.copy(folders = listOf(folder(10, "   "))))
        damaged(good.copy(folders = listOf(folder(10, "Films"), folder(12, "films"))))
        damaged(good.copy(folders = listOf(folder(10, "A", "COMFORT"), folder(12, "B", "COMFORT"))))
        damaged(good.copy(folders = listOf(folder(10, "A", "SECRET"))))
    }

    @Test fun overTheLimitsIsTooLarge() {
        assertThrows(ArchiveException.TooLarge::class.java) { check(good.copy(entries = listOf(entry(1).copy(title = "x".repeat(1_001))))) }
        assertThrows(ArchiveException.TooLarge::class.java) { check(good.copy(entries = listOf(entry(1).copy(body = "x".repeat(1_000_001))))) }
    }

    @Test fun theFilesMustBeExactlyWhatTheJournalNeeds() {
        damaged(good, mediaPaths(good) - "audio/${id(30)}")
        damaged(good, mediaPaths(good) + "images/${id(77)}")
    }

    @Test fun manifestCountsMustMatch() {
        val wrong = manifestFor(good).let { it.copy(counts = it.counts.copy(entries = 5)) }
        assertThrows(ArchiveException.Damaged::class.java) { check(good, manifest = wrong) }
    }

    private fun manifestBytes(m: ManifestDto) = BackupJson.json.encodeToString(ManifestDto.serializer(), m).toByteArray()

    private val sha = "a".repeat(64)

    @Test fun theManifestListsSafeFilesOnce() {
        val ok = manifestFor(good).copy(files = listOf(FileDto("journal.json", 10, sha), FileDto("images/${id(20)}", 5, sha)))
        assertEquals(setOf("journal.json", "images/${id(20)}"), BackupValidation.manifest(manifestBytes(ok)).second.keys)
        for (bad in listOf("../x", "/images/${id(20)}", "images/../${id(20)}", "images/x/${id(20)}", "secrets/${id(20)}", "images/${id(20)}.jpg")) {
            val m = ok.copy(files = listOf(FileDto("journal.json", 10, sha), FileDto(bad, 5, sha)))
            assertThrows(bad, ArchiveException.Damaged::class.java) { BackupValidation.manifest(manifestBytes(m)) }
        }
        val twice = ok.copy(files = ok.files + ok.files.last())
        assertThrows(ArchiveException.Damaged::class.java) { BackupValidation.manifest(manifestBytes(twice)) }
        val noJournal = ok.copy(files = listOf(FileDto("images/${id(20)}", 5, sha)))
        assertThrows(ArchiveException.Damaged::class.java) { BackupValidation.manifest(manifestBytes(noJournal)) }
        val badSha = ok.copy(files = listOf(FileDto("journal.json", 10, "XYZ")))
        assertThrows(ArchiveException.Damaged::class.java) { BackupValidation.manifest(manifestBytes(badSha)) }
    }

    @Test fun aNewerVersionSaysSo() {
        val newer = manifestFor(good, formatVersion = 2).copy(files = listOf(FileDto("journal.json", 1, sha)))
        assertThrows(ArchiveException.Newer::class.java) { BackupValidation.manifest(manifestBytes(newer)) }
        val newerSchema = manifestFor(good, schemaVersion = 8).copy(files = listOf(FileDto("journal.json", 1, sha)))
        assertThrows(ArchiveException.Newer::class.java) { BackupValidation.manifest(manifestBytes(newerSchema)) }
        val older = manifestFor(good, schemaVersion = 6).copy(files = listOf(FileDto("journal.json", 1, sha)))
        assertThrows(ArchiveException.Damaged::class.java) { BackupValidation.manifest(manifestBytes(older)) }
    }
}
