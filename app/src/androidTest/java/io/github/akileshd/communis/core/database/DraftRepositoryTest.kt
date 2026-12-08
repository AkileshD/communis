package io.github.akileshd.communis.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.repository.RoomDraftRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.domain.model.DraftContent
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.SaveDraftResult
import io.github.akileshd.communis.domain.model.UpdateEntryResult
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DraftRepositoryTest {
    private val db = inMemoryEncryptedDb()
    private val clock = MutableClock()
    private val drafts = RoomDraftRepository(db, clock, UuidIdGenerator())
    private val entries = RoomEntryRepository(db, clock, UuidIdGenerator())
    private val day = LocalDate.of(2026, 3, 1)

    @After fun tearDown() = db.close()

    private fun content(body: String, entryId: String? = null, title: String? = null) =
        DraftContent(entryId, title, body, day)

    private suspend fun saved(id: String?, c: DraftContent) = (drafts.save(id, c) as SaveDraftResult.Saved).draft

    @Test fun saveCreatesThenUpdatesSameDraft() = runTest {
        val first = saved(null, content("one"))
        clock.advance(5)
        val second = saved(first.id, content("one two", title = "T"))
        assertEquals(first.id, second.id)
        assertEquals(first.createdAt, second.createdAt)
        assertEquals(clock.now, second.updatedAt)
        assertEquals(second, drafts.get(first.id))
    }

    @Test fun blankContentIsNeverStoredAndDeletesExisting() = runTest {
        assertEquals(SaveDraftResult.Blank, drafts.save(null, content("   ", title = " ")))
        assertNull(drafts.observeLatest().first())
        val d = saved(null, content("text"))
        assertEquals(SaveDraftResult.Blank, drafts.save(d.id, content("")))
        assertNull(drafts.get(d.id))
    }

    @Test fun latestIsMostRecentlyEdited() = runTest {
        val a = saved(null, content("a"))
        clock.advance(1)
        val b = saved(null, content("b"))
        assertEquals(b.id, drafts.observeLatest().first()?.id)
        clock.advance(1)
        saved(a.id, content("a2"))
        assertEquals(a.id, drafts.observeLatest().first()?.id)
    }

    @Test fun oneDraftPerEntryAndMissingEntryRejected() = runTest {
        val e = entries.create(EntryContent(null, "body", day))
        val d1 = saved(null, content("edit 1", entryId = e.id))
        val d2 = saved(null, content("edit 2", entryId = e.id))
        assertEquals(d1.id, d2.id)
        assertEquals("edit 2", drafts.getForEntry(e.id)?.body)
        assertEquals(SaveDraftResult.EntryNotFound, drafts.save(null, content("x", entryId = "missing")))
    }

    @Test fun createAndUpdateConsumeDraftInSameTransaction() = runTest {
        val d = saved(null, content("new"))
        val e = entries.create(EntryContent(null, "new", day), draftId = d.id)
        assertNull(drafts.get(d.id))
        val edit = saved(null, content("changed", entryId = e.id))
        val r = entries.update(e.id, EntryContent(null, "changed", day), draftId = edit.id)
        assertTrue(r is UpdateEntryResult.Updated)
        assertNull(drafts.getForEntry(e.id))
    }

    @Test fun deletingEntryDeletesItsDraft() = runTest {
        val e = entries.create(EntryContent(null, "body", day))
        val d = saved(null, content("edit", entryId = e.id))
        assertNotNull(drafts.get(d.id))
        entries.delete(e.id)
        assertNull(drafts.get(d.id))
    }

    @Test fun createAssignsStableDefaultCoverKey() = runTest {
        val e = entries.create(EntryContent(null, "body", day))
        assertNotNull(e.defaultCoverKey)
        val u = (entries.update(e.id, EntryContent("T", "b", day)) as UpdateEntryResult.Updated).entry
        assertEquals(e.defaultCoverKey, u.defaultCoverKey)
    }
}
