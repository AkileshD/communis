package io.github.akileshd.communis.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.repository.RoomDraftRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomFolderRepository
import io.github.akileshd.communis.core.database.repository.RoomImageRefRepository
import io.github.akileshd.communis.domain.model.DraftContent
import io.github.akileshd.communis.domain.model.Entry
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.FolderNameResult
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.model.NewImageRef
import io.github.akileshd.communis.domain.model.SearchExcerpt
import io.github.akileshd.communis.domain.model.SearchFilters
import io.github.akileshd.communis.domain.model.SearchQuery
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Search v1 (DECISIONS.md #107) on the real SQLCipher database: every filter alone and combined. */
@RunWith(AndroidJUnit4::class)
class SearchDaoTest {
    private val db = inMemoryEncryptedDb()
    private val clock = MutableClock()
    private val entries = RoomEntryRepository(db, clock, UuidIdGenerator())
    private val folders = RoomFolderRepository(db, clock, UuidIdGenerator())
    private val images = RoomImageRefRepository(db, clock, UuidIdGenerator())
    private val drafts = RoomDraftRepository(db, clock, UuidIdGenerator())

    private lateinit var frieren: Entry // Jan 10, pinned, photo, in Anime
    private lateinit var perfectDays: Entry // Feb 3, photo, in Films
    private lateinit var amelie: Entry // Mar 20, pinned, designed cover, in Films
    private lateinit var notes: Entry // Mar 20 (created later), designed cover, no folder
    private lateinit var anime: String
    private lateinit var films: String

    @After fun tearDown() = db.close()

    @Before fun seed() = runTest {
        anime = (folders.create("Anime") as FolderNameResult.Success).folder.id
        films = (folders.create("Films") as FolderNameResult.Success).folder.id
        frieren = entry("Frieren, episode 10", "The **quiet** journey after the hero's party.", d(1, 10), photo = true)
        perfectDays = entry("Perfect Days", "Toilets, trees and Lou Reed. A quiet morning routine.", d(2, 3), photo = true)
        amelie = entry(null, "Amélie\nA quiet café in Montmartre.", d(3, 20), photo = false)
        clock.advance(60)
        notes = entry("Notes", "Nothing about films here.", d(3, 20), photo = false)
        entries.setPinned(frieren.id, true)
        entries.setPinned(amelie.id, true)
        folders.addEntry(frieren.id, anime)
        folders.addEntry(perfectDays.id, films)
        folders.addEntry(amelie.id, films)
    }

    private fun d(month: Int, day: Int): LocalDate = LocalDate.of(2026, month, day)

    private suspend fun entry(title: String?, body: String, date: LocalDate, photo: Boolean): Entry {
        val cover = if (photo) images.add(NewImageRef(ImageSource.DEVICE, 300, 400, "image/jpeg", 10)).id else null
        return entries.create(EntryContent(title, body, date, coverImageId = cover))
    }

    private suspend fun ids(text: String, filters: SearchFilters = SearchFilters()): List<String> =
        entries.search(SearchQuery.of(text, filters, FtsQuery::build)).first().map { it.id }

    @Test fun idleEmitsNothing() = runTest {
        assertEquals(emptyList<String>(), ids(""))
    }

    @Test fun textOnly() = runTest {
        assertEquals(listOf(amelie.id, perfectDays.id, frieren.id), ids("quiet"))
        assertEquals(listOf(frieren.id), ids("frieren episode"))
    }

    @Test fun diacriticsAreIgnored() = runTest {
        assertEquals(listOf(amelie.id), ids("amelie"))
        assertEquals(listOf(amelie.id), ids("CAFE montmartre"))
    }

    @Test fun dateFromAlone() = runTest {
        assertEquals(listOf(notes.id, amelie.id, perfectDays.id), ids("", SearchFilters(from = d(2, 3))))
    }

    @Test fun dateToAloneIsInclusive() = runTest {
        assertEquals(listOf(perfectDays.id, frieren.id), ids("", SearchFilters(to = d(2, 3))))
    }

    @Test fun dateRangeInclusiveBothEnds() = runTest {
        assertEquals(listOf(notes.id, amelie.id, perfectDays.id), ids("", SearchFilters(from = d(2, 3), to = d(3, 20))))
        assertEquals(listOf(notes.id, amelie.id), ids("", SearchFilters(from = d(3, 20), to = d(3, 20))))
    }

    @Test fun invalidRangeEmitsNothing() = runTest {
        assertEquals(emptyList<String>(), ids("quiet", SearchFilters(from = d(3, 1), to = d(1, 1))))
    }

    @Test fun folderAlone() = runTest {
        assertEquals(listOf(amelie.id, perfectDays.id), ids("", SearchFilters(folderId = films)))
        assertEquals(listOf(frieren.id), ids("", SearchFilters(folderId = anime)))
    }

    @Test fun pinnedAlone() = runTest {
        assertEquals(listOf(amelie.id, frieren.id), ids("", SearchFilters(pinnedOnly = true)))
    }

    @Test fun hasPhotoAlone() = runTest {
        assertEquals(listOf(perfectDays.id, frieren.id), ids("", SearchFilters(hasPhoto = true)))
    }

    @Test fun filtersCombined() = runTest {
        assertEquals(listOf(amelie.id), ids("", SearchFilters(folderId = films, pinnedOnly = true)))
        assertEquals(listOf(perfectDays.id), ids("", SearchFilters(folderId = films, hasPhoto = true)))
        assertEquals(emptyList<String>(), ids("", SearchFilters(folderId = films, pinnedOnly = true, hasPhoto = true)))
        assertEquals(listOf(frieren.id), ids("", SearchFilters(to = d(2, 1), pinnedOnly = true, hasPhoto = true, folderId = anime)))
    }

    @Test fun textPlusFilters() = runTest {
        assertEquals(listOf(amelie.id, perfectDays.id), ids("quiet", SearchFilters(folderId = films)))
        assertEquals(listOf(perfectDays.id, frieren.id), ids("quiet", SearchFilters(hasPhoto = true)))
        assertEquals(listOf(frieren.id), ids("quiet", SearchFilters(to = d(1, 31), pinnedOnly = true)))
        assertEquals(emptyList<String>(), ids("lou", SearchFilters(pinnedOnly = true)))
    }

    @Test fun projectionAndExcerpt() = runTest {
        val hit = entries.search(SearchQuery.of("quiet", SearchFilters(folderId = anime), FtsQuery::build)).first().single()
        assertEquals("Frieren, episode 10", hit.title)
        assertTrue(hit.pinned)
        assertNotNull(hit.coverImageId)
        assertEquals(d(1, 10), hit.experiencedOn)
        assertTrue(hit.bodyPrefix.startsWith("The quiet journey"))
        val excerpt = SearchExcerpt.parse(requireNotNull(hit.excerpt))
        assertEquals(listOf("quiet"), excerpt.filter { it.matched }.map { it.text })
    }

    @Test fun filterOnlyHasNoExcerptAndShortPrefix() = runTest {
        entries.create(EntryContent("Long", "x".repeat(5_000), d(4, 1)))
        val hit = entries.search(SearchQuery.of("", SearchFilters(from = d(4, 1)), FtsQuery::build)).first().single()
        assertNull(hit.excerpt)
        assertEquals(240, hit.bodyPrefix.length)
    }

    @Test fun draftsNeverAppear() = runTest {
        drafts.save(null, DraftContent(null, "Draft about frieren", "unsaved quiet words zebra", d(1, 10)))
        assertEquals(emptyList<String>(), ids("zebra"))
        assertEquals(listOf(frieren.id), ids("frieren"))
        assertEquals(4, ids("", SearchFilters(from = d(1, 1))).size)
    }

    @Test fun resultsUpdateWhenEntriesChange() = runTest {
        val query = SearchQuery.of("quiet", SearchFilters(folderId = films), FtsQuery::build)
        val seen = Channel<List<String>>(Channel.UNLIMITED)
        // Collected on real threads: Room's invalidation tracker runs on its own executors.
        backgroundScope.launch(Dispatchers.Default) { entries.search(query).collect { list -> seen.send(list.map { it.id }) } }
        assertEquals(listOf(amelie.id, perfectDays.id), seen.receive())
        val added = entries.create(EntryContent("Paterson", "Another quiet film.", d(5, 1)))
        folders.addEntry(added.id, films)
        var latest = seen.receive()
        while (latest.size < 3) latest = seen.receive()
        assertEquals(listOf(added.id, amelie.id, perfectDays.id), latest)
        entries.delete(amelie.id)
        while (latest.size != 2) latest = seen.receive()
        assertEquals(listOf(added.id, perfectDays.id), latest)
    }
}
