package io.github.akileshd.communis.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.repository.RoomDraftRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomFolderRepository
import io.github.akileshd.communis.domain.model.DraftContent
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.EntrySort
import io.github.akileshd.communis.domain.model.FolderNameResult
import io.github.akileshd.communis.domain.model.SaveDraftResult
import io.github.akileshd.communis.domain.model.SearchFilters
import io.github.akileshd.communis.domain.model.SearchQuery
import io.github.akileshd.communis.domain.model.WaitingLetters
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Letters to later on the encrypted database (DECISIONS.md #160). The clock starts at 8 Dec 2026, 10:00 UTC. */
@RunWith(AndroidJUnit4::class)
class LetterTest {
    private val db = inMemoryEncryptedDb()
    private val clock = MutableClock()
    private val entries = RoomEntryRepository(db, clock, UuidIdGenerator(), ZoneOffset.UTC)
    private val folders = RoomFolderRepository(db, clock, UuidIdGenerator(), ZoneOffset.UTC)
    private val drafts = RoomDraftRepository(db, clock, UuidIdGenerator())
    private val today = LocalDate.of(2026, 12, 8)
    private val day = 86_400L

    @After fun tearDown() = db.close()

    private fun content(title: String, opensOn: LocalDate?) = EntryContent(title, "body about lanterns", today, opensOn = opensOn)

    private suspend fun search(text: String) = entries.search(SearchQuery.of(text, SearchFilters(), FtsQuery::build)).first()

    @Test fun aWaitingLetterIsInNoListButSearchFindsItAndSaysWhen() = runTest {
        val plain = entries.create(content("Plain", null))
        val letter = entries.create(content("Dear me", today.plusDays(2)))
        val folder = (folders.create("F") as FolderNameResult.Success).folder
        listOf(plain, letter).forEach {
            folders.addEntry(it.id, folder.id)
            entries.setPinned(it.id, true)
        }
        suspend fun lists() = listOf(
            entries.observeEntries(EntrySort.EXPERIENCED_ON).first(),
            entries.observeEntries(EntrySort.CREATED_AT).first(),
            entries.observePinned().first(),
            entries.observeEntriesInFolder(folder.id, EntrySort.EXPERIENCED_ON).first(),
            entries.observeEntriesInFolder(folder.id, EntrySort.CREATED_AT).first(),
        ).map { list -> list.map { it.id }.toSet() }
        assertTrue(lists().all { it == setOf(plain.id) })
        assertEquals(1, folders.observeFolderSummaries().first().single { it.folder.builtIn == null }.entryCount)
        assertEquals(WaitingLetters(1, today.plusDays(2)), entries.observeWaitingLetters().first())
        assertTrue(entries.observeArrivedLetters().first().isEmpty())
        val found = search("lanterns").associateBy { it.id }
        assertEquals(today.plusDays(2), found.getValue(letter.id).opensOn)
        assertNull(found.getValue(plain.id).opensOn)
        assertFalse("too early to count as read", entries.markLetterRead(letter.id))

        // Its day comes.
        clock.advance(2 * day)
        assertTrue(lists().all { it == setOf(plain.id, letter.id) })
        assertEquals(2, folders.observeFolderSummaries().first().single { it.folder.builtIn == null }.entryCount)
        assertEquals(WaitingLetters.NONE, entries.observeWaitingLetters().first())
        assertEquals(listOf(letter.id), entries.observeArrivedLetters().first().map { it.id })
        assertNull(search("lanterns").first { it.id == letter.id }.opensOn)
    }

    @Test fun anArrivedLetterStaysOnTopUntilTheDayAfterItWasOpened() = runTest {
        val letter = entries.create(content("Dear me", today.plusDays(1)))
        // Nobody opens the app for a month: it is still there.
        clock.advance(30 * day)
        assertEquals(1, entries.observeArrivedLetters().first().size)
        val updatedAt = entries.getEntry(letter.id)?.updatedAt
        assertTrue(entries.markLetterRead(letter.id))
        assertFalse(entries.markLetterRead(letter.id))
        assertEquals("reading is not editing", updatedAt, entries.getEntry(letter.id)?.updatedAt)
        assertEquals("still there today", 1, entries.observeArrivedLetters().first().size)
        clock.advance(day)
        assertTrue(entries.observeArrivedLetters().first().isEmpty())
        assertEquals("an ordinary entry now", 1, entries.observeEntries(EntrySort.EXPERIENCED_ON).first().size)
    }

    @Test fun aLaterDateMakesItWaitAndArriveAgain() = runTest {
        val letter = entries.create(content("Dear me", today.plusDays(1)))
        clock.advance(day)
        entries.markLetterRead(letter.id)
        entries.update(letter.id, content("Dear me", today.plusDays(1)))
        assertTrue("an edit alone keeps it read", entries.getEntry(letter.id)?.letterReadAt != null)
        entries.update(letter.id, content("Dear me", today.plusDays(9)))
        assertNull(entries.getEntry(letter.id)?.letterReadAt)
        assertEquals(1, entries.observeWaitingLetters().first().count)
    }

    @Test fun draftsKeepTheDate() = runTest {
        val saved = drafts.save(null, DraftContent(null, "Dear me", "b", today, null, today.plusYears(1))) as SaveDraftResult.Saved
        assertEquals(today.plusYears(1), drafts.get(saved.draft.id)?.opensOn)
    }

    @Test fun ordinaryEntriesAreNeverLetters() = runTest {
        val e = entries.create(content("Plain", null))
        assertFalse(entries.markLetterRead(e.id))
        assertEquals(WaitingLetters.NONE, entries.observeWaitingLetters().first())
        assertTrue(entries.observeArrivedLetters().first().isEmpty())
    }
}
