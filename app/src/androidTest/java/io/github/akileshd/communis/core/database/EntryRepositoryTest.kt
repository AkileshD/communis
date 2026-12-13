package io.github.akileshd.communis.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomFolderRepository
import io.github.akileshd.communis.core.database.repository.RoomImageRefRepository
import io.github.akileshd.communis.domain.model.DeleteEntryResult
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.EntrySort
import io.github.akileshd.communis.domain.model.FolderNameResult
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.model.NewImageRef
import io.github.akileshd.communis.domain.model.UpdateEntryResult
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EntryRepositoryTest {
    private val db = inMemoryEncryptedDb()
    private val clock = MutableClock()
    private val entries = RoomEntryRepository(db, clock, UuidIdGenerator())
    private val folders = RoomFolderRepository(db, clock, UuidIdGenerator())
    private val images = RoomImageRefRepository(db, clock, UuidIdGenerator())

    @After fun tearDown() = db.close()

    private fun content(body: String, day: Int = 1, title: String? = null, cover: String? = null) =
        EntryContent(title, body, LocalDate.of(2026, 1, day), coverImageId = cover)

    private suspend fun newImage() = images.add(NewImageRef(ImageSource.DEVICE, 1200, 800, "image/jpeg", 1234))

    @Test fun createSetsDerivedFields() = runTest {
        val e = entries.create(content("**bold** words", title = "  "))
        assertNull("blank title becomes null", e.title)
        assertEquals("bold words", e.bodyPlain)
        assertEquals(clock.now, e.createdAt)
        assertEquals(e.createdAt, e.updatedAt)
        assertFalse(e.pinned)
        assertEquals(e, entries.getEntry(e.id))
    }

    @Test fun updateKeepsCreatedAtAndBumpsUpdatedAt() = runTest {
        val e = entries.create(content("first"))
        clock.advance(60)
        val result = entries.update(e.id, content("second *draft*", day = 5, title = "T"))
        val updated = (result as UpdateEntryResult.Updated).entry
        assertEquals(e.createdAt, updated.createdAt)
        assertEquals(clock.now, updated.updatedAt)
        assertEquals("second draft", updated.bodyPlain)
        assertEquals(LocalDate.of(2026, 1, 5), updated.experiencedOn)
        assertEquals(updated, entries.getEntry(e.id))
        assertEquals(listOf(e.id), entries.search("draft").first().map { it.id })
        assertTrue(entries.search("first").first().isEmpty())
    }

    @Test fun updateMissingIsNotFound() = runTest {
        assertEquals(UpdateEntryResult.NotFound, entries.update("nope", content("x")))
    }

    @Test fun sortOrders() = runTest {
        val older = entries.create(content("older experience", day = 1))
        clock.advance(10)
        val newer = entries.create(content("newer experience", day = 9))
        clock.advance(10)
        val latestWritten = entries.create(content("written last", day = 3))

        assertEquals(
            listOf(newer.id, latestWritten.id, older.id),
            entries.observeEntries(EntrySort.EXPERIENCED_ON).first().map { it.id },
        )
        assertEquals(
            listOf(latestWritten.id, newer.id, older.id),
            entries.observeEntries(EntrySort.CREATED_AT).first().map { it.id },
        )
    }

    @Test fun pinning() = runTest {
        val a = entries.create(content("a"))
        val b = entries.create(content("b"))
        assertTrue(entries.setPinned(a.id, true))
        clock.advance(5)
        assertTrue(entries.setPinned(b.id, true))
        assertEquals(listOf(b.id, a.id), entries.observePinned().first().map { it.id })
        assertTrue(entries.setPinned(b.id, false))
        val unpinned = entries.getEntry(b.id)
        assertEquals(false, unpinned?.pinned)
        assertNull(unpinned?.pinnedAt)
        assertEquals(listOf(a.id), entries.observePinned().first().map { it.id })
        assertFalse(entries.setPinned("missing", true))
    }

    @Test fun deleteRemovesEntryMembershipsAndSearch() = runTest {
        val e = entries.create(content("searchable words"))
        val folder = (folders.create("Films") as FolderNameResult.Success).folder
        folders.addEntry(e.id, folder.id)

        assertEquals(DeleteEntryResult.Deleted(emptyList()), entries.delete(e.id))
        assertNull(entries.getEntry(e.id))
        assertTrue(entries.observeEntriesInFolder(folder.id, EntrySort.CREATED_AT).first().isEmpty())
        assertTrue(entries.search("searchable").first().isEmpty())
        assertEquals(1, folders.observeFolders().first().count { it.builtIn == null })
        assertEquals(DeleteEntryResult.NotFound, entries.delete(e.id))
    }

    @Test fun deleteReportsOrphanedCoverOnlyWhenUnreferenced() = runTest {
        val img = newImage()
        val a = entries.create(content("a", cover = img.id))
        val b = entries.create(content("b", cover = img.id))

        assertEquals(DeleteEntryResult.Deleted(emptyList()), entries.delete(a.id))
        assertEquals(img, images.get(img.id))
        assertEquals(DeleteEntryResult.Deleted(listOf(img.id)), entries.delete(b.id))
        assertNull(images.get(img.id))
    }

    @Test fun changingCoverReportsOldOneAsOrphaned() = runTest {
        val old = newImage()
        val new = newImage()
        val e = entries.create(content("x", cover = old.id))
        val result = entries.update(e.id, content("x", cover = new.id)) as UpdateEntryResult.Updated
        assertEquals(listOf(old.id), result.orphanedImageIds)
        assertNull(images.get(old.id))
        assertEquals(new.id, result.entry.coverImageId)
    }

    @Test fun unknownCoverIsRejectedByForeignKey() = runTest {
        val error = runCatching { entries.create(content("x", cover = "no-such-image")) }.exceptionOrNull()
        assertTrue("foreign keys must be enforced, got $error", error != null)
    }

    @Test fun orphanSweepQueryRemovesOnlyOldUnreferencedRefs() = runTest {
        val used = newImage()
        val orphanOld = newImage()
        clock.advance(2 * 3600)
        val orphanNew = newImage()
        entries.create(EntryContent("t", "b", LocalDate.of(2026, 1, 1), coverImageId = used.id))
        val cutoff = clock.instant().minusSeconds(3600)
        assertEquals(listOf(orphanOld.id), images.deleteUnreferencedCreatedBefore(cutoff))
        assertEquals(setOf(used.id, orphanNew.id), images.allIds())
    }
}
