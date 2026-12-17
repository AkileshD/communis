package io.github.akileshd.communis.feature.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.feature.editor.domain.CoverChoice
import io.github.akileshd.communis.feature.editor.domain.SaveEntry
import io.github.akileshd.communis.feature.editor.ui.EditorError
import io.github.akileshd.communis.feature.editor.ui.EditorViewModel
import io.github.akileshd.communis.feature.editor.ui.FormatAction
import io.github.akileshd.communis.feature.share.PendingShareHolder
import io.github.akileshd.communis.testing.FakeDraftRepository
import io.github.akileshd.communis.testing.FakeEntryRepository
import io.github.akileshd.communis.testing.FakeFolderRepository
import io.github.akileshd.communis.testing.FakeImageRefRepository
import io.github.akileshd.communis.testing.FakeAudioRepository
import io.github.akileshd.communis.testing.FakeAudioStore
import io.github.akileshd.communis.testing.FakeCameraFiles
import io.github.akileshd.communis.testing.FakeDrawingRepository
import io.github.akileshd.communis.testing.FakeDrawingStore
import io.github.akileshd.communis.testing.FakeImageStore
import io.github.akileshd.communis.testing.T0
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val entries = FakeEntryRepository()
    private val folders = FakeFolderRepository().also { entries.folders = it }
    private val drafts = FakeDraftRepository().also { entries.drafts = it }
    private val refs = FakeImageRefRepository()
    private val images = FakeImageStore(refs)
    private val audioRepo = FakeAudioRepository()
    private val audioStore = FakeAudioStore(audioRepo)
    private val drawingStore = FakeDrawingStore()
    private val drawings = FakeDrawingRepository(refs)
    private val diaries = io.github.akileshd.communis.testing.FakeDiaryRepository(entries)
    private val camera = FakeCameraFiles(java.nio.file.Files.createTempDirectory("camera").toFile().apply { deleteOnExit() })
    private val clock = Clock.fixed(T0, ZoneOffset.UTC)
    // 10:00 UTC on 8 Dec is already 9 Dec in Kiritimati (UTC+14): the default date is local.
    private val zone = ZoneId.of("Pacific/Kiritimati")

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    /** Stands in for @ApplicationScope; same scheduler, so advanceUntilIdle runs its work. */
    private val appScope = CoroutineScope(dispatcher + SupervisorJob())

    @After fun tearDown() {
        appScope.cancel()
        Dispatchers.resetMain()
    }

    private val shares = PendingShareHolder(appScope)
    private var ids = 0

    private fun TestScope.vm(entryId: String? = null, draftId: String? = null, shareKey: String? = null) = EditorViewModel(
        SavedStateHandle(
            mapOf(EditorViewModel.ARG_ENTRY_ID to entryId, EditorViewModel.ARG_DRAFT_ID to draftId, EditorViewModel.ARG_SHARE_KEY to shareKey),
        ),
        entries, drafts, folders, SaveEntry(entries, refs, images, audioStore, drawingStore), images, refs, shares, audioRepo, audioStore, drawingStore, camera, drawings, diaries, { "editor-${ids++}" }, clock, zone, appScope,
    ).also { advanceUntilIdle() }

    private fun body(text: String) = TextFieldValue(text, TextRange(text.length))

    @Test fun newEntryDefaultsToLocalToday() = runTest(dispatcher) {
        val vm = vm()
        assertEquals(LocalDate.of(2026, 12, 9), vm.uiState.value.experiencedOn)
        assertTrue(vm.uiState.value.isNew)
        assertFalse(vm.uiState.value.canSave)
    }

    @Test fun autosavesAfterDelayOnlyOnce() = runTest(dispatcher) {
        val vm = vm()
        vm.onTitleChange("S")
        vm.onTitleChange("St")
        vm.onBodyChange(body("Long takes."))
        advanceTimeBy(EditorViewModel.AUTOSAVE_DELAY_MS - 1)
        assertEquals(0, drafts.saves)
        advanceUntilIdle()
        assertEquals(1, drafts.saves)
        val d = drafts.drafts.value.values.single()
        assertEquals("St", d.title)
        assertEquals("Long takes.", d.body)
        assertTrue(vm.uiState.value.hasDraft)
    }

    @Test fun selectionOnlyChangeDoesNotAutosave() = runTest(dispatcher) {
        val vm = vm()
        vm.onBodyChange(body("text"))
        advanceUntilIdle()
        val saves = drafts.saves
        vm.onBodyChange(TextFieldValue("text", TextRange(1)))
        advanceUntilIdle()
        assertEquals(saves, drafts.saves)
    }

    @Test fun blankDraftIsRemoved() = runTest(dispatcher) {
        val vm = vm()
        vm.onBodyChange(body("x"))
        advanceUntilIdle()
        vm.onBodyChange(body(""))
        advanceUntilIdle()
        assertTrue(drafts.drafts.value.isEmpty())
        assertFalse(vm.uiState.value.hasDraft)
    }

    @Test fun flushWritesPendingChangeImmediately() = runTest(dispatcher) {
        val vm = vm()
        vm.onBodyChange(body("before leaving"))
        vm.flush()
        advanceTimeBy(1)
        assertEquals("before leaving", drafts.drafts.value.values.single().body)
    }

    @Test fun saveConsumesDraftAndPendingAutosaveCannotRecreateIt() = runTest(dispatcher) {
        val vm = vm()
        vm.onBodyChange(body("first"))
        advanceUntilIdle()
        vm.onBodyChange(body("first, edited")) // autosave pending
        vm.onSaveClick()
        assertTrue(vm.uiState.value.showCoverSheet)
        vm.onCoverChosen(CoverChoice.Default)
        advanceUntilIdle()
        vm.flush()
        advanceUntilIdle()
        val saved = vm.uiState.value.savedEntryId
        assertNotNull(saved)
        assertEquals("first, edited", entries.entries.value.getValue(requireNotNull(saved)).body)
        assertTrue("draft consumed", drafts.drafts.value.isEmpty())
    }

    @Test fun pickedImageBecomesCoverWithAccent() = runTest(dispatcher) {
        images.succeedWith(accent = 0xFF336699.toInt())
        val vm = vm()
        vm.onBodyChange(body("with a picture"))
        vm.onCoverChosen(CoverChoice.Picked("content://picker/1"))
        advanceUntilIdle()
        val e = entries.entries.value.values.single()
        assertNotNull(e.coverImageId)
        assertEquals(0xFF336699.toInt(), e.accentColor)
    }

    @Test fun failedImportKeepsDraftAndReportsError() = runTest(dispatcher) {
        val vm = vm()
        vm.onBodyChange(body("keep me"))
        advanceUntilIdle()
        vm.onCoverChosen(CoverChoice.Picked("content://picker/bad"))
        advanceUntilIdle()
        assertEquals(EditorError.ImageUnsupported, vm.uiState.value.error)
        assertNull(vm.uiState.value.savedEntryId)
        assertEquals("keep me", drafts.drafts.value.values.single().body)
        assertTrue(entries.entries.value.isEmpty())
    }

    @Test fun failedWriteRemovesFreshlyImportedImage() = runTest(dispatcher) {
        images.succeedWith(accent = 0)
        entries.failWrites = true
        val vm = vm()
        vm.onBodyChange(body("x"))
        vm.onCoverChosen(CoverChoice.Picked("content://picker/1"))
        advanceUntilIdle()
        assertEquals(EditorError.SaveFailed, vm.uiState.value.error)
        assertEquals(1, images.deleted.size)
        assertTrue(refs.refs.isEmpty())
    }

    @Test fun editingResumesExistingDraftAndKeepsCover() = runTest(dispatcher) {
        val e = entries.create(EntryContent("Title", "old body", LocalDate.of(2026, 1, 1), coverImageId = "img", accentColor = 7))
        drafts.save(null, io.github.akileshd.communis.domain.model.DraftContent(e.id, "Title", "unsaved edit", LocalDate.of(2026, 1, 2)))
        val vm = vm(entryId = e.id)
        val s = vm.uiState.value
        assertEquals("unsaved edit", s.body.text)
        assertEquals(LocalDate.of(2026, 1, 2), s.experiencedOn)
        assertTrue(s.hasDraft)
        assertTrue(s.hasCoverImage)
        vm.onCoverChosen(CoverChoice.Keep)
        advanceUntilIdle()
        val updated = entries.entries.value.getValue(e.id)
        assertEquals("unsaved edit", updated.body)
        assertEquals("img", updated.coverImageId)
        assertEquals(7, updated.accentColor)
        assertTrue(drafts.drafts.value.isEmpty())
        assertTrue("cover kept, nothing deleted", images.deleted.isEmpty())
    }

    @Test fun replacingCoverDeletesOldFile() = runTest(dispatcher) {
        val e = entries.create(EntryContent(null, "b", LocalDate.of(2026, 1, 1), coverImageId = "old"))
        val vm = vm(entryId = e.id)
        vm.onCoverChosen(CoverChoice.Default)
        advanceUntilIdle()
        assertEquals(listOf("old"), images.deleted)
    }

    @Test fun discardDeletesDraftAndCloses() = runTest(dispatcher) {
        val vm = vm()
        vm.onBodyChange(body("throw away"))
        advanceUntilIdle()
        vm.onDiscardDraft()
        advanceUntilIdle()
        assertTrue(drafts.drafts.value.isEmpty())
        assertTrue(vm.uiState.value.closed)
    }

    @Test fun formattingWrapsSelection() = runTest(dispatcher) {
        val vm = vm()
        vm.onBodyChange(TextFieldValue("a word here", TextRange(2, 6)))
        vm.onFormat(FormatAction.Bold)
        assertEquals("a **word** here", vm.uiState.value.body.text)
        assertEquals(TextRange(4, 8), vm.uiState.value.body.selection)
    }

    @Test fun missingEntryReportsError() = runTest(dispatcher) {
        val vm = vm(entryId = "gone")
        assertEquals(EditorError.EntryMissing, vm.uiState.value.error)
    }
}
