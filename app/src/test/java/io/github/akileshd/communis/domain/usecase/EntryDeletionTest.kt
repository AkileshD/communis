package io.github.akileshd.communis.domain.usecase

import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.testing.FakeEntryRepository
import io.github.akileshd.communis.testing.FakeAudioStore
import io.github.akileshd.communis.testing.FakeDrawingStore
import io.github.akileshd.communis.testing.FakeImageStore
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EntryDeletionTest {
    private val entries = FakeEntryRepository()
    private val images = FakeImageStore()

    @Test fun deletesAfterTheUndoWindowAndCleansImages() = runTest {
        val e = entries.create(EntryContent("Aftersun", "b", LocalDate.of(2026, 12, 1), coverImageId = "00000000-0000-4000-8000-000000000009"))
        val deletion = EntryDeletion(entries, images, FakeAudioStore(), FakeDrawingStore(), { it }, backgroundScope)
        deletion.request(e.id, "Aftersun")
        assertEquals(setOf(e.id), deletion.hidden.value)
        assertEquals(EntryDeletion.Request(e.id, "Aftersun"), deletion.lastRequest.value)
        advanceTimeBy(EntryDeletion.UNDO_WINDOW_MS - 1)
        runCurrent()
        assertTrue(entries.deleted.isEmpty())
        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf(e.id), entries.deleted)
        assertEquals(listOf("00000000-0000-4000-8000-000000000009"), images.deleted)
        assertTrue(deletion.hidden.value.isEmpty())
        assertNull(deletion.lastRequest.value)
    }

    @Test fun undoKeepsTheEntry() = runTest {
        val e = entries.create(EntryContent("Aftersun", "b", LocalDate.of(2026, 12, 1)))
        val deletion = EntryDeletion(entries, images, FakeAudioStore(), FakeDrawingStore(), { it }, backgroundScope)
        deletion.request(e.id, null)
        deletion.undo(e.id)
        advanceTimeBy(EntryDeletion.UNDO_WINDOW_MS * 2)
        runCurrent()
        assertTrue(entries.deleted.isEmpty())
        assertTrue(deletion.hidden.value.isEmpty())
        assertNull(deletion.lastRequest.value)
    }

    @Test fun dismissingTheSnackbarStillDeletes() = runTest {
        val e = entries.create(EntryContent("Aftersun", "b", LocalDate.of(2026, 12, 1)))
        val deletion = EntryDeletion(entries, images, FakeAudioStore(), FakeDrawingStore(), { it }, backgroundScope)
        deletion.request(e.id, null)
        deletion.dismiss(e.id)
        assertNull(deletion.lastRequest.value)
        assertEquals(setOf(e.id), deletion.hidden.value)
        advanceTimeBy(EntryDeletion.UNDO_WINDOW_MS + 1)
        runCurrent()
        assertEquals(listOf(e.id), entries.deleted)
    }

    @Test fun databaseFailureShowsTheEntryAgainAndReports() = runTest {
        val e = entries.create(EntryContent("Aftersun", "b", LocalDate.of(2026, 12, 1)))
        entries.failDelete = true
        val deletion = EntryDeletion(entries, images, FakeAudioStore(), FakeDrawingStore(), { it }, backgroundScope)
        deletion.request(e.id, null)
        advanceTimeBy(EntryDeletion.UNDO_WINDOW_MS + 1)
        runCurrent()
        assertTrue(deletion.hidden.value.isEmpty())
        assertNotNull(deletion.failure.value as? EntryDeletion.Failure.NotDeleted)
    }

    @Test fun accessibilitySettingsLengthenTheWindow() = runTest {
        val e = entries.create(EntryContent("Aftersun", "b", LocalDate.of(2026, 12, 1)))
        val deletion = EntryDeletion(entries, images, FakeAudioStore(), FakeDrawingStore(), { it * 3 }, backgroundScope)
        deletion.request(e.id, null)
        advanceTimeBy(EntryDeletion.UNDO_WINDOW_MS * 2)
        runCurrent()
        assertTrue(entries.deleted.isEmpty())
        advanceTimeBy(EntryDeletion.UNDO_WINDOW_MS + 1)
        runCurrent()
        assertEquals(listOf(e.id), entries.deleted)
    }

    @Test fun closeButtonDeletesAtOnce() = runTest {
        val e = entries.create(EntryContent("Aftersun", "b", LocalDate.of(2026, 12, 1)))
        val deletion = EntryDeletion(entries, images, FakeAudioStore(), FakeDrawingStore(), { it }, backgroundScope)
        deletion.request(e.id, null)
        deletion.deleteNow(e.id)
        runCurrent()
        assertEquals(listOf(e.id), entries.deleted)
        assertNull(deletion.lastRequest.value)
        assertTrue(deletion.hidden.value.isEmpty())
        advanceTimeBy(EntryDeletion.UNDO_WINDOW_MS * 2)
        runCurrent()
        assertEquals(listOf(e.id), entries.deleted) // not deleted twice
    }
}
