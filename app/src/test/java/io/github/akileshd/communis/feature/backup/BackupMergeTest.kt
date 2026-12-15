package io.github.akileshd.communis.feature.backup

import io.github.akileshd.communis.feature.backup.data.MembershipDto
import io.github.akileshd.communis.feature.backup.domain.BackupMerge
import io.github.akileshd.communis.feature.backup.domain.PhoneFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The merge rules (DECISIONS.md #187, #194, #198 e, f). */
class BackupMergeTest {
    @Test fun intoAnEmptyJournalEverythingIsAdded() {
        val j = journal(
            entries = listOf(entry(1, body = "a\n${voice(30)}\n${picture(20)}", cover = 21), entry(2)),
            drafts = listOf(draft(3), draft(4, entry = 2)),
            folders = listOf(folder(10, "Films"), folder(11, "Comfort pile", "COMFORT")),
            memberships = listOf(MembershipDto(id(1), id(10)), MembershipDto(id(2), id(11))),
            images = listOf(image(20), image(21)),
            audio = listOf(audio(30)),
            markers = listOf(marker(31, 30)),
        )
        val plan = BackupMerge.plan(phone(), j)
        assertEquals(2, plan.summary.entries)
        assertEquals(2, plan.summary.drafts)
        assertEquals("the Comfort pile merges, Films is new", 1, plan.summary.folders)
        assertEquals(2, plan.summary.images)
        assertEquals(1, plan.summary.audio)
        assertEquals(1, plan.markers.size)
        assertEquals(0, plan.summary.entriesAlreadyHere)
        assertTrue(MembershipDto(id(2), id(900)) in plan.memberships)
        assertTrue(MembershipDto(id(1), id(10)) in plan.memberships)
    }

    @Test fun anEntryAlreadyOnThePhoneIsSkippedWhateverTheDates() {
        val newer = entry(1).copy(updatedAt = 99_999_999L, title = "changed")
        val plan = BackupMerge.plan(phone(entries = setOf(id(1))), journal(entries = listOf(newer, entry(2))))
        assertEquals(listOf(id(2)), plan.entries.map { it.id })
        assertEquals(1, plan.summary.entriesAlreadyHere)
    }

    @Test fun foldersMatchByNameKeyAndNewOnesGoAfterThePhones() {
        val phoneFolders = listOf(PhoneFolder(id(900), "comfort pile", "COMFORT"), PhoneFolder(id(901), "films", null))
        val j = journal(
            entries = listOf(entry(1)),
            folders = listOf(folder(10, "FILMS"), folder(11, "Books", sort = 0), folder(12, "Music", sort = 1)),
            memberships = listOf(MembershipDto(id(1), id(10)), MembershipDto(id(1), id(11))),
        )
        val plan = BackupMerge.plan(phone(folders = phoneFolders, maxSort = 4), j)
        assertEquals(listOf("Books", "Music"), plan.folders.map { it.name })
        assertEquals(listOf(5, 6), plan.folders.map { it.sortOrder })
        assertTrue("the entry joins the phone's Films", MembershipDto(id(1), id(901)) in plan.memberships)
        assertEquals(2, plan.summary.folders)
    }

    @Test fun membershipsComeOnlyForImportedEntries() {
        val j = journal(entries = listOf(entry(1), entry(2)), folders = listOf(folder(10, "Films")),
            memberships = listOf(MembershipDto(id(1), id(10)), MembershipDto(id(2), id(10))))
        val plan = BackupMerge.plan(phone(entries = setOf(id(1))), j)
        assertEquals(listOf(MembershipDto(id(2), id(10))), plan.memberships)
    }

    @Test fun threadsJoinByIdAndAThreadOfOneIsCleared() {
        val j = journal(entries = listOf(entry(1, thread = 50), entry(2, thread = 50), entry(3, thread = 51), entry(4, thread = 52)))
        // 1 is already here: 2 alone would be a thread of one, but the phone has 1 in thread 50.
        val plan = BackupMerge.plan(phone(entries = setOf(id(1)), threads = mapOf(id(50) to 2, id(52) to 1)), j)
        val byId = plan.entries.associateBy { it.id }
        assertEquals(id(50), byId.getValue(id(2)).threadId)
        assertNull("a thread of one is cleared", byId.getValue(id(3)).threadId)
        assertEquals("joins the phone's thread", id(52), byId.getValue(id(4)).threadId)
    }

    @Test fun draftsFollowTheRules() {
        val j = journal(
            entries = listOf(entry(1), entry(2)),
            drafts = listOf(draft(3), draft(4, entry = 1), draft(5, entry = 2), draft(6, link = 1), draft(7, link = 77), draft(8)),
        )
        val plan = BackupMerge.plan(phone(entries = setOf(id(2)), drafts = setOf(id(8)), editDrafted = setOf(id(2))), j)
        val ids = plan.drafts.map { it.id }
        assertTrue(id(3) in ids)
        assertTrue("an edit draft of an added entry", id(4) in ids)
        assertTrue("its entry already has a draft here", id(5) !in ids)
        assertTrue("already here", id(8) !in ids)
        assertEquals(id(1), plan.drafts.first { it.id == id(6) }.linkToEntryId)
        assertNull("a link to an entry in neither place is dropped", plan.drafts.first { it.id == id(7) }.linkToEntryId)
    }

    @Test fun anEditDraftOfAnEntryAlreadyHereWithNoDraftIsAdded() {
        val plan = BackupMerge.plan(phone(entries = setOf(id(1))), journal(entries = listOf(entry(1)), drafts = listOf(draft(4, entry = 1))))
        assertEquals(listOf(id(4)), plan.drafts.map { it.id })
    }

    @Test fun mediaComesOnlyWhenUsedAndNotOnThePhone() {
        val j = journal(
            entries = listOf(entry(1, body = picture(20) + "\n" + picture(40), cover = 22), entry(2, body = voice(31))),
            images = listOf(image(20), image(21), image(22), image(23), image(24)),
            audio = listOf(audio(30), audio(31)),
            markers = listOf(marker(35, 30), marker(36, 31)),
            drawings = listOf(drawing(40, render = 23, base = 24), drawing(41, render = 21)),
        )
        val plan = BackupMerge.plan(phone(entries = setOf(id(2)), images = setOf(id(22))), j)
        assertEquals(setOf(id(20), id(23), id(24)), plan.images.map { it.id }.toSet())
        assertEquals(listOf(id(40)), plan.drawings.map { it.id })
        assertTrue("entry 2 is skipped, so its audio isn't needed", plan.audio.isEmpty())
        assertTrue("markers only with their audio", plan.markers.isEmpty())
    }

    @Test fun aCoverDrawnOnBringsItsDrawing() {
        val j = journal(entries = listOf(entry(1, cover = 21)), images = listOf(image(20), image(21)), drawings = listOf(drawing(40, render = 21, base = 20)))
        val plan = BackupMerge.plan(phone(), j)
        assertEquals(listOf(id(40)), plan.drawings.map { it.id })
        assertEquals(setOf(id(20), id(21)), plan.images.map { it.id }.toSet())
    }

    @Test fun nothingNewMeansNothingToAdd() {
        val j = journal(entries = listOf(entry(1)))
        assertTrue(BackupMerge.plan(phone(entries = setOf(id(1))), j).summary.nothingToAdd)
    }
}
