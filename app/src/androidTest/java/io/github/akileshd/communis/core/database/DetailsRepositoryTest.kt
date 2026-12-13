package io.github.akileshd.communis.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.repository.RoomDraftRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomFolderRepository
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.details.Experience
import io.github.akileshd.communis.domain.details.FavouriteMoment
import io.github.akileshd.communis.domain.details.FixedStamp
import io.github.akileshd.communis.domain.details.Stamp
import io.github.akileshd.communis.domain.model.BuiltInFolder
import io.github.akileshd.communis.domain.model.DeleteFolderResult
import io.github.akileshd.communis.domain.model.DraftContent
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.FolderNameResult
import io.github.akileshd.communis.domain.model.LinkEntryResult
import io.github.akileshd.communis.domain.model.NewEntryRelations
import io.github.akileshd.communis.domain.model.SaveDraftResult
import io.github.akileshd.communis.domain.model.SearchFilters
import io.github.akileshd.communis.domain.model.SearchQuery
import io.github.akileshd.communis.domain.model.UpdateEntryResult
import io.github.akileshd.communis.domain.text.EntryText
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Round 4 on the encrypted database (DECISIONS.md #166–#176): threads, Comfort pile, details search, draft relations. */
@RunWith(AndroidJUnit4::class)
class DetailsRepositoryTest {
    private val db = inMemoryEncryptedDb()
    private val clock = MutableClock()
    private val entries = RoomEntryRepository(db, clock, UuidIdGenerator())
    private val folders = RoomFolderRepository(db, clock, UuidIdGenerator())
    private val drafts = RoomDraftRepository(db, clock, UuidIdGenerator())

    @After fun tearDown() = db.close()

    private suspend fun entry(title: String, day: Int, details: EntryDetails = EntryDetails.EMPTY, body: String = "Words here.") =
        entries.create(EntryContent(title, body, LocalDate.of(2026, 1, day), details = details))

    private suspend fun thread(id: String) = entries.observeThread(id).first().map { it.id }

    // --- Threads (#167) ---

    @Test fun linkingOrdersByExperiencedOnOldestFirst() = runTest {
        val ep11 = entry("Frieren, episode 11", 20)
        val ep10 = entry("Frieren, episode 10", 10)
        val ep12 = entry("Frieren, episode 12", 30)
        assertEquals(LinkEntryResult.Linked, entries.link(ep12.id, ep11.id))
        assertEquals(LinkEntryResult.Linked, entries.link(ep10.id, ep12.id))
        val order = listOf(ep10.id, ep11.id, ep12.id)
        assertEquals(order, thread(ep10.id))
        assertEquals(order, thread(ep12.id))
        assertEquals(1, setOf(ep10, ep11, ep12).map { entries.getEntry(it.id)?.threadId }.toSet().size)
    }

    @Test fun twoThreadsMergeIntoTheTargets() = runTest {
        val a1 = entry("A1", 1)
        val a2 = entry("A2", 2)
        val b1 = entry("B1", 3)
        val b2 = entry("B2", 4)
        entries.link(a1.id, a2.id)
        entries.link(b1.id, b2.id)
        val bThread = entries.getEntry(b1.id)?.threadId
        entries.link(a1.id, b1.id)
        assertEquals(listOf(a1.id, a2.id, b1.id, b2.id), thread(a2.id))
        assertEquals(bThread, entries.getEntry(a2.id)?.threadId)
    }

    @Test fun selfLinkAndMissingEntriesAreRefused() = runTest {
        val a = entry("A", 1)
        assertEquals(LinkEntryResult.SelfLink, entries.link(a.id, a.id))
        assertEquals(LinkEntryResult.NotFound, entries.link(a.id, "nope"))
        assertTrue(thread(a.id).isEmpty())
    }

    @Test fun unlinkTakesOneOutAndClearsAThreadOfOne() = runTest {
        val a = entry("A", 1)
        val b = entry("B", 2)
        val c = entry("C", 3)
        entries.link(a.id, b.id)
        entries.link(c.id, b.id)
        assertTrue(entries.unlink(a.id))
        assertTrue(thread(a.id).isEmpty())
        assertEquals(listOf(b.id, c.id), thread(b.id))
        assertTrue(entries.unlink(b.id))
        assertNull(entries.getEntry(c.id)?.threadId)
        assertFalse(entries.unlink(c.id))
    }

    @Test fun deleteShrinksTheThreadInTheSameTransaction() = runTest {
        val a = entry("A", 1)
        val b = entry("B", 2)
        val c = entry("C", 3)
        entries.link(a.id, b.id)
        entries.link(c.id, b.id)
        entries.delete(a.id)
        assertEquals(listOf(b.id, c.id), thread(c.id))
        entries.delete(b.id)
        assertNull(entries.getEntry(c.id)?.threadId)
        assertTrue(thread(c.id).isEmpty())
    }

    @Test fun threadFlowFollowsLinksAndDates() = runTest {
        val a = entry("A", 5)
        val b = entry("B", 6)
        val seen = Channel<List<String>>(Channel.UNLIMITED)
        // Collected on real threads: Room's invalidation tracker runs on its own executors.
        backgroundScope.launch(Dispatchers.Default) { entries.observeThread(a.id).collect { list -> seen.send(list.map { it.id }) } }
        assertEquals(emptyList<String>(), seen.receive())
        entries.link(a.id, b.id)
        var latest = seen.receive()
        while (latest != listOf(a.id, b.id)) latest = seen.receive()
        // Moving A after B reorders it.
        entries.update(a.id, EntryContent("A", "Words here.", LocalDate.of(2026, 1, 9)))
        while (latest != listOf(b.id, a.id)) latest = seen.receive()
        entries.unlink(a.id)
        while (latest.isNotEmpty()) latest = seen.receive()
    }

    @Test fun waitingLettersAreLeftOutOfOtherThreads() = runTest {
        val a = entry("A", 1)
        val letter = entries.create(EntryContent("Letter", "Later.", LocalDate.of(2026, 1, 2), opensOn = LocalDate.of(2027, 1, 1)))
        entries.link(letter.id, a.id)
        assertEquals(listOf(a.id), thread(a.id))
        assertEquals(listOf(a.id, letter.id), thread(letter.id))
    }

    // --- Draft relations and marks (#175, #176) ---

    @Test fun draftKeepsMarksAndANewEntrysRelations() = runTest {
        val target = entry("Frieren, episode 9", 1)
        val details = EntryDetails(listOf(Stamp.Fixed(FixedStamp.STAYED), Stamp.Custom("cozy")), Experience.AGAIN, true, FavouriteMoment(4360, "the bell"))
        val saved = drafts.save(null, DraftContent(null, null, "", LocalDate.of(2026, 1, 2), details = details, relations = NewEntryRelations(target.id, true)))
        val draft = (saved as SaveDraftResult.Saved).draft
        val back = drafts.get(draft.id)
        assertEquals(details, back?.details)
        assertEquals(NewEntryRelations(target.id, true), back?.relations)
        // A saved entry's draft never keeps relations (they act at once).
        val edit = drafts.save(null, DraftContent(target.id, "t", "b", LocalDate.of(2026, 1, 1), relations = NewEntryRelations(target.id, true)))
        assertEquals(NewEntryRelations(), (edit as SaveDraftResult.Saved).draft.relations)
    }

    @Test fun createAppliesTheDraftsLinkAndComfortPile() = runTest {
        val target = entry("Frieren, episode 9", 1)
        val e = entries.create(EntryContent("Frieren, episode 10", "b", LocalDate.of(2026, 1, 2)), relations = NewEntryRelations(target.id, inComfortPile = true))
        assertEquals(listOf(target.id, e.id), thread(e.id))
        assertNotNull(e.threadId)
        assertTrue(folders.observeInComfortPile(e.id).first())
    }

    @Test fun aLinkToAnEntryThatIsGoneIsDroppedQuietly() = runTest {
        val target = entry("Gone", 1)
        val draft = (drafts.save(null, DraftContent(null, "New", "b", LocalDate.of(2026, 1, 2), relations = NewEntryRelations(target.id))) as SaveDraftResult.Saved).draft
        entries.delete(target.id)
        // The FK has cleared the draft's link.
        assertNull(drafts.get(draft.id)?.relations?.linkToEntryId)
        val e = entries.create(EntryContent("New", "b", LocalDate.of(2026, 1, 2)), draft.id, NewEntryRelations("missing-id"))
        assertNull(entries.getEntry(e.id)?.threadId)
        assertNull(drafts.get(draft.id))
    }

    // --- Details search and word count (#174) ---

    @Test fun searchFindsCustomStampWordsAndTheMomentNoteButWordsDontCount() = runTest {
        val details = EntryDetails(listOf(Stamp.Custom("lighthouse"), Stamp.Fixed(FixedStamp.CRIED)), moment = FavouriteMoment(760, "the funicular scene"))
        val e = entry("Perfect Days", 1, details, body = "Toilets and trees.")
        entry("Other", 2, body = "Nothing like it.")
        suspend fun ids(text: String) = entries.search(SearchQuery.of(text, SearchFilters(), FtsQuery::build)).first().map { it.id }
        assertEquals(listOf(e.id), ids("lighthouse"))
        assertEquals(listOf(e.id), ids("funicular"))
        assertEquals(listOf(e.id), ids("cried"))
        assertEquals(3, EntryText.wordCount(entries.getEntry(e.id)!!.bodyPlain))
        // Changing the marks re-indexes them.
        assertTrue(entries.setDetails(e.id, EntryDetails(listOf(Stamp.Custom("harbour")))))
        assertEquals(emptyList<String>(), ids("lighthouse"))
        assertEquals(emptyList<String>(), ids("funicular"))
        assertEquals(listOf(e.id), ids("harbour"))
        // And an update through the editor path too.
        val r = entries.update(e.id, EntryContent("Perfect Days", "Toilets and trees.", LocalDate.of(2026, 1, 1), details = EntryDetails(unfinished = true)))
        assertTrue(r is UpdateEntryResult.Updated)
        assertEquals(emptyList<String>(), ids("harbour"))
        assertTrue(entries.search(SearchQuery.of("toilets", SearchFilters(), FtsQuery::build)).first().single().unfinished)
    }

    @Test fun ownStampWordsAreSuggestedNewestFirst() = runTest {
        entry("A", 1, EntryDetails(listOf(Stamp.Custom("cozy"), Stamp.Fixed(FixedStamp.CRIED))))
        clock.advance(10)
        entry("B", 2, EntryDetails(listOf(Stamp.Custom("rain"), Stamp.Custom("Cozy"))))
        assertEquals(listOf("rain", "Cozy"), entries.observeOwnStampWords().first())
    }

    @Test fun titleSearchMatchesTitlesOnly() = runTest {
        val f = entry("Frieren, episode 10", 1, body = "Nothing about it")
        entry("Other", 2, body = "frieren in the body only")
        assertEquals(listOf(f.id), entries.searchTitles("frier").first().map { it.id })
    }

    // --- Comfort pile (#171) ---

    @Test fun comfortPileExistsFirstAndCantBeRenamedDeletedOrCopied() = runTest {
        folders.create("Anime")
        val list = folders.observeFolders().first()
        val pile = list.first()
        assertEquals(BuiltInFolder.COMFORT, pile.builtIn)
        assertEquals("Comfort pile", pile.name)
        assertEquals(1, list.count { it.builtIn != null })
        assertEquals(FolderNameResult.BuiltIn, folders.rename(pile.id, "Cosy"))
        assertEquals(DeleteFolderResult.BuiltIn, folders.delete(pile.id))
        assertEquals(FolderNameResult.DuplicateName, folders.create("comfort PILE"))
        val anime = list.single { it.name == "Anime" }
        assertEquals(FolderNameResult.DuplicateName, folders.rename(anime.id, "Comfort pile"))
        assertEquals(DeleteFolderResult.Deleted, folders.delete(anime.id))
        assertEquals(listOf(pile), folders.observeFolders().first())
        assertEquals(pile.id, folders.observeFolderSummaries().first().first().folder.id)
    }

    @Test fun comfortSwitchAddsAndRemoves() = runTest {
        val e = entry("Perfect Days", 1)
        assertFalse(folders.observeInComfortPile(e.id).first())
        folders.setInComfortPile(e.id, true)
        assertTrue(folders.observeInComfortPile(e.id).first())
        val pile = folders.observeFolders().first().first()
        assertEquals(1, folders.observeFolderSummaries().first().first { it.folder.id == pile.id }.entryCount)
        folders.setInComfortPile(e.id, false)
        assertFalse(folders.observeInComfortPile(e.id).first())
    }
}
