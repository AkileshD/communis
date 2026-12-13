package io.github.akileshd.communis.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomFolderRepository
import io.github.akileshd.communis.domain.model.DeleteFolderResult
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.EntrySort
import io.github.akileshd.communis.domain.model.FolderMembershipResult
import io.github.akileshd.communis.domain.model.FolderNameResult
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FolderRepositoryTest {
    private val db = inMemoryEncryptedDb()
    private val clock = MutableClock()
    private val entries = RoomEntryRepository(db, clock, UuidIdGenerator())
    private val folders = RoomFolderRepository(db, clock, UuidIdGenerator())

    @After fun tearDown() = db.close()

    private suspend fun folder(name: String) = (folders.create(name) as FolderNameResult.Success).folder

    private suspend fun entry(body: String) = entries.create(EntryContent(null, body, LocalDate.of(2026, 1, 1)))

    @Test fun createTrimsAndAppends() = runTest {
        val a = folder("  Films ")
        val b = folder("Books")
        assertEquals("Films", a.name)
        assertEquals(listOf(0, 1), listOf(a.sortOrder, b.sortOrder))
        assertEquals(listOf(a, b), folders.observeFolders().first().filter { it.builtIn == null })
    }

    @Test fun blankNamesRejected() = runTest {
        assertEquals(FolderNameResult.BlankName, folders.create("   "))
        val f = folder("x")
        assertEquals(FolderNameResult.BlankName, folders.rename(f.id, ""))
    }

    @Test fun duplicateNamesRejectedIgnoringCase() = runTest {
        folder("Films")
        assertEquals(FolderNameResult.DuplicateName, folders.create("films"))
        assertEquals(FolderNameResult.DuplicateName, folders.create("  FILMS "))
        val other = folder("Books")
        assertEquals(FolderNameResult.DuplicateName, folders.rename(other.id, "fILMs"))
        assertEquals(2, folders.observeFolders().first().count { it.builtIn == null })
    }

    @Test fun renameToOwnNameInOtherCaseAllowed() = runTest {
        val f = folder("films")
        assertEquals(FolderNameResult.Success(f.copy(name = "Films")), folders.rename(f.id, "Films"))
    }

    @Test fun tooLongRejected() = runTest {
        assertEquals(FolderNameResult.TooLong, folders.create("x".repeat(51)))
        val f = folder("x".repeat(50))
        assertEquals(FolderNameResult.TooLong, folders.rename(f.id, "y".repeat(51)))
    }

    @Test fun rename() = runTest {
        val f = folder("Old")
        assertEquals(FolderNameResult.Success(f.copy(name = "New")), folders.rename(f.id, " New "))
        assertEquals(FolderNameResult.NotFound, folders.rename("missing", "x"))
    }

    @Test fun entryCanBeInSeveralFolders() = runTest {
        val e = entry("x")
        val a = folder("A")
        val b = folder("B")
        assertEquals(FolderMembershipResult.Success, folders.addEntry(e.id, a.id))
        assertEquals(FolderMembershipResult.Success, folders.addEntry(e.id, b.id))
        assertEquals(FolderMembershipResult.Success, folders.addEntry(e.id, b.id))
        assertEquals(setOf(a.id, b.id), folders.observeFolderIdsForEntry(e.id).first())
        assertEquals(listOf(e.id), entries.observeEntriesInFolder(b.id, EntrySort.EXPERIENCED_ON).first().map { it.id })

        assertTrue(folders.removeEntry(e.id, a.id))
        assertFalse(folders.removeEntry(e.id, a.id))
        assertEquals(setOf(b.id), folders.observeFolderIdsForEntry(e.id).first())
    }

    @Test fun membershipValidatesBothSides() = runTest {
        val e = entry("x")
        val f = folder("F")
        assertEquals(FolderMembershipResult.EntryNotFound, folders.addEntry("missing", f.id))
        assertEquals(FolderMembershipResult.FolderNotFound, folders.addEntry(e.id, "missing"))
    }

    @Test fun deletingFolderKeepsEntries() = runTest {
        val e = entry("keep me")
        val f = folder("F")
        folders.addEntry(e.id, f.id)
        assertEquals(DeleteFolderResult.Deleted, folders.delete(f.id))
        assertEquals(DeleteFolderResult.NotFound, folders.delete(f.id))
        assertNotNull(entries.getEntry(e.id))
        assertTrue(folders.observeFolderIdsForEntry(e.id).first().isEmpty())
    }

    @Test fun summariesCountEntriesAndIncludeEmptyFolders() = runTest {
        val a = folder("A")
        val b = folder("B")
        val e1 = entry("one")
        val e2 = entry("two")
        folders.addEntry(e1.id, a.id)
        folders.addEntry(e2.id, a.id)
        folders.addEntry(e1.id, b.id)
        folders.removeEntry(e1.id, b.id)
        val summaries = folders.observeFolderSummaries().first().filter { it.folder.builtIn == null }
        assertEquals(listOf(a.id to 2, b.id to 0), summaries.map { it.folder.id to it.entryCount })
        assertEquals(a, folders.observeFolder(a.id).first())
        folders.delete(a.id)
        assertEquals(null, folders.observeFolder(a.id).first())
    }
}
