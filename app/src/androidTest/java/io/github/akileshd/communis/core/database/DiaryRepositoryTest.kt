package io.github.akileshd.communis.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.repository.RoomDiaryRepository
import io.github.akileshd.communis.core.database.repository.RoomDraftRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomFolderRepository
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.details.Experience
import io.github.akileshd.communis.domain.model.BuiltInDiary
import io.github.akileshd.communis.domain.model.DiaryResult
import io.github.akileshd.communis.domain.model.DraftContent
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.SaveDraftResult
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

/** Diaries on the encrypted database (DECISIONS.md #233). */
@RunWith(AndroidJUnit4::class)
class DiaryRepositoryTest {
    private val db = inMemoryEncryptedDb()
    private val clock = MutableClock()
    private val entries = RoomEntryRepository(db, clock, UuidIdGenerator())
    private val drafts = RoomDraftRepository(db, clock, UuidIdGenerator())
    private val folders = RoomFolderRepository(db, clock, UuidIdGenerator())
    private val diaries = RoomDiaryRepository(db, clock, UuidIdGenerator())

    @After fun tearDown() = db.close()

    private suspend fun builtIn(kind: BuiltInDiary) = diaries.diaries().first().first { it.builtIn == kind }

    private suspend fun entry(title: String, date: LocalDate, diaryId: String?, details: EntryDetails = EntryDetails.EMPTY, opensOn: LocalDate? = null) =
        entries.create(EntryContent(title, "Words.", date, opensOn = opensOn, details = details.copy(diaryId = diaryId)))

    @Test fun aNewJournalHasTheFourBuiltInsInOrder() = runTest {
        val list = diaries.diaries().first()
        assertEquals(listOf("Anime & Manga", "Movies", "TV", "Books"), list.map { it.name })
        assertEquals(BuiltInDiary.entries, list.map { it.builtIn })
    }

    @Test fun rowsAreNewestFirstWithoutWaitingLettersAndFollowChanges() = runTest {
        val movies = builtIn(BuiltInDiary.MOVIES).id
        val a = entry("A", LocalDate.of(2026, 11, 2), movies)
        clock.advance(10)
        val b = entry("B", LocalDate.of(2026, 12, 1), movies, EntryDetails(experience = Experience.AGAIN))
        clock.advance(10)
        val sameDayLater = entry("C", LocalDate.of(2026, 12, 1), movies)
        entry("Letter", LocalDate.of(2026, 12, 1), movies, opensOn = LocalDate.of(2027, 12, 1))
        entry("Elsewhere", LocalDate.of(2026, 12, 3), builtIn(BuiltInDiary.TV).id)
        val nowhere = entry("Nowhere", LocalDate.of(2026, 12, 3), null)
        entry("Letter to no diary", LocalDate.of(2026, 12, 1), null, opensOn = LocalDate.of(2027, 12, 1))
        assertEquals("Others", listOf(nowhere.id), diaries.diaryRows(null).first().map { it.id })
        val rows = diaries.diaryRows(movies).first()
        assertEquals(listOf(sameDayLater.id, b.id, a.id), rows.map { it.id })
        assertEquals(Experience.AGAIN, rows[1].details.experience)
        assertFalse(rows[0].pinned || rows[0].inThread || rows[0].inComfortPile || rows[0].hasVoice)

        entries.setPinned(a.id, true)
        folders.setInComfortPile(a.id, true)
        entries.link(a.id, b.id)
        val again = diaries.diaryRows(movies).first().first { it.id == a.id }
        assertTrue(again.pinned && again.inComfortPile && again.inThread)

        assertTrue(diaries.setDiary(a.id, null))
        assertEquals(listOf(sameDayLater.id, b.id), diaries.diaryRows(movies).first().map { it.id })
        assertEquals("out of a diary is in Others", listOf(nowhere.id, a.id), diaries.diaryRows(null).first().map { it.id })
        assertEquals("every entry but the letters", 5, diaries.observeVisibleDiaryEntryCount().first())
    }

    @Test fun theRulesHold() = runTest {
        val books = builtIn(BuiltInDiary.BOOKS)
        assertEquals(DiaryResult.BuiltIn, diaries.rename(books.id, "Novels"))
        assertEquals(DiaryResult.BuiltIn, diaries.delete(books.id))
        assertEquals(DiaryResult.DuplicateName, diaries.create(" movies "))
        assertEquals("Others is the app's own", DiaryResult.DuplicateName, diaries.create("OTHERS"))
        assertEquals(DiaryResult.BlankName, diaries.create("  "))
        assertEquals(DiaryResult.TooLong, diaries.create("x".repeat(31)))
        val games = (diaries.create("Games") as DiaryResult.Success).diary
        assertEquals(4, games.sortOrder)
        assertEquals("a user diary can't be hidden", DiaryResult.NotFound, diaries.setHidden(games.id, true))
        (2..8).forEach { assertTrue(diaries.create("Own $it") is DiaryResult.Success) }
        assertEquals("12 in all, hidden or not", DiaryResult.Full, diaries.create("One more"))
        assertTrue(diaries.rename(games.id, "Video games") is DiaryResult.Success)
        assertEquals(DiaryResult.DuplicateName, diaries.rename(games.id, "TV"))

        assertEquals(DiaryResult.DuplicateName, diaries.rename(games.id, "Others"))

        // Hiding keeps the entries in it; they come back when shown.
        val e = entry("Dune", LocalDate.of(2026, 3, 3), books.id)
        assertTrue(diaries.setHidden(books.id, true) is DiaryResult.Success)
        assertEquals(0, diaries.observeVisibleDiaryEntryCount().first())
        assertEquals(books.id, entries.getEntry(e.id)?.details?.diaryId)
        assertTrue("not in Others", diaries.diaryRows(null).first().isEmpty())
        assertEquals("hidden ones go last", books.id, diaries.diaries().first().last().id)
        diaries.setHidden(books.id, false)
        assertEquals(1, diaries.observeVisibleDiaryEntryCount().first())

        // Deleting a user diary takes its entries out of it, nothing else.
        val g = entry("Outer Wilds", LocalDate.of(2026, 3, 4), games.id)
        assertEquals(1, diaries.summaries().first().first { it.diary.id == games.id }.entryCount)
        assertTrue(diaries.delete(games.id) is DiaryResult.Success)
        assertNull(entries.getEntry(g.id)?.details?.diaryId)
        assertEquals("Outer Wilds", entries.getEntry(g.id)?.title)
        assertEquals(listOf(g.id), diaries.diaryRows(null).first().map { it.id })

        val order = diaries.diaries().first().map { it.id }.reversed()
        diaries.reorder(order)
        assertEquals(order, diaries.summaries().first().map { it.diary.id })
    }

    @Test fun aDraftCarriesTheDiaryAndSaveAppliesIt() = runTest {
        val tv = builtIn(BuiltInDiary.TV).id
        val saved = drafts.save(null, DraftContent(null, null, "", LocalDate.of(2026, 5, 5), details = EntryDetails(diaryId = tv)))
        val draft = (saved as SaveDraftResult.Saved).draft
        assertEquals("a diary alone keeps the draft", tv, draft.details.diaryId)
        val e = entries.create(EntryContent("Severance", "s2", draft.experiencedOn, details = draft.details), draftId = draft.id)
        assertEquals(tv, entries.getEntry(e.id)?.details?.diaryId)
        assertNull(drafts.get(draft.id))
        // A diary deleted while a draft names it: the save drops it quietly.
        val own = (diaries.create("Shows") as DiaryResult.Success).diary
        val d2 = (drafts.save(null, DraftContent(null, "t", "b", LocalDate.of(2026, 5, 6), details = EntryDetails(diaryId = own.id))) as SaveDraftResult.Saved).draft
        diaries.delete(own.id)
        assertNull(drafts.get(d2.id)?.details?.diaryId)
        val e2 = entries.create(EntryContent("t", "b", d2.experiencedOn, details = EntryDetails(diaryId = own.id)), draftId = d2.id)
        assertNull(entries.getEntry(e2.id)?.details?.diaryId)
    }
}
