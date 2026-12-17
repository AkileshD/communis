package io.github.akileshd.communis.feature.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import io.github.akileshd.communis.domain.model.ImageLayout
import io.github.akileshd.communis.domain.model.ImageLimit
import io.github.akileshd.communis.domain.model.ImageToken
import io.github.akileshd.communis.domain.text.BodyPieces
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.core.storage.ImportImageResult
import io.github.akileshd.communis.feature.editor.domain.CoverChoice
import io.github.akileshd.communis.feature.editor.domain.SaveEntry
import io.github.akileshd.communis.domain.model.DrawPage
import io.github.akileshd.communis.domain.model.DrawingContent
import io.github.akileshd.communis.domain.model.Stroke
import io.github.akileshd.communis.feature.drawing.domain.SaveDrawing
import io.github.akileshd.communis.testing.BASE_ACCENT
import io.github.akileshd.communis.testing.FakeDrawingRenderer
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
/** Where a drawing goes in the editor (DECISIONS.md #142, #143, #150), with fakes. */
class EditorDrawingTest {
    private val dispatcher = StandardTestDispatcher()
    private val entries = FakeEntryRepository()
    private val folders = FakeFolderRepository().also { entries.folders = it }
    private val drafts = FakeDraftRepository().also { entries.drafts = it }
    private val refs = FakeImageRefRepository().apply {
        // A picture is in use while the stored draft's body names it.
        referenced = { id -> drafts.drafts.value.values.any { id in BodyTokens.imageIds(it.body) || it.cover?.imageId == id } ||
            entries.entries.value.values.any { e -> e.coverImageId == id } }
    }
    private val images = FakeImageStore(refs).apply { succeedWith(0) }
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

    private val saveDrawing = SaveDrawing(drawings, drawingStore, FakeDrawingRenderer(), images, refs)

    private suspend fun TestScope.draw(vm: EditorViewModel, strokes: Int = 1) {
        val session = requireNotNull(vm.uiState.value.drawing)
        val content = DrawingContent(session.page, List(strokes) { Stroke(0, 0.01f, floatArrayOf(0.1f, 0.1f)) })
        vm.drawingSaved(session, requireNotNull(saveDrawing(session.id, session.baseImageId, session.aspect, content)))
        advanceUntilIdle()
    }

    private fun EditorViewModel.tokens() = BodyTokens.images(uiState.value.body.text)

    private fun EditorViewModel.close() = drawingClosed(requireNotNull(uiState.value.drawing))

    private fun TestScope.editor() = vm().also { advanceUntilIdle() }

    /** Ids must be UUIDs to become tokens. */
    private fun uuid(n: Int) = "dddddddd-dddd-4ddd-8ddd-%012d".format(n)

    private fun TestScope.vm(handle: SavedStateHandle = SavedStateHandle()) = EditorViewModel(
        handle, entries, drafts, folders, SaveEntry(entries, refs, images, audioStore, drawingStore), images, refs, shares, audioRepo, audioStore, drawingStore, camera, drawings, diaries,
        { uuid(ids++) }, clock, zone, appScope,
    )

    @Test fun aBlankDrawingLandsAtTheCursorOnceHoweverOftenItIsStored() = runTest(dispatcher) {
        val vm = editor()
        vm.onBodyChange(TextFieldValue("one\ntwo", TextRange(3)))
        vm.drawBlank(night = true)
        val session = requireNotNull(vm.uiState.value.drawing)
        assertEquals(DrawPage.Night, session.page)
        assertEquals(0.75f, session.aspect, 0f)
        draw(vm)
        draw(vm, strokes = 2)
        assertEquals("one\n${BodyTokens.imageToken(ImageToken(session.id))}\ntwo", vm.uiState.value.body.text)
        assertEquals(vm.uiState.value.body.text, drafts.drafts.value.values.single().body)
        vm.close()
        assertNull(vm.uiState.value.drawing)
        assertTrue(vm.uiState.value.images.getValue(session.id).drawing)
        assertFalse(vm.uiState.value.images.getValue(session.id).hasBase)
    }

    @Test fun drawingOnAPhotoKeepsLayoutCaptionAndThePhotoAndRemovingBringsItBack() = runTest(dispatcher) {
        val vm = editor()
        vm.addImages(listOf("content://p/1"))
        advanceUntilIdle()
        vm.setImageLayout(1, ImageLayout.Scrap)
        vm.setImageCaption(1, "tower")
        val photo = vm.tokens().single().id
        vm.drawOn(1)
        advanceUntilIdle()
        val session = requireNotNull(vm.uiState.value.drawing)
        assertEquals(photo, session.baseImageId)
        assertEquals(DrawPage.Image, session.page)
        draw(vm)
        vm.close()
        assertEquals(ImageToken(session.id, ImageLayout.Scrap, "tower"), vm.tokens().single())
        assertTrue(photo in refs.refs)
        assertTrue(vm.uiState.value.images.getValue(session.id).hasBase)
        // Opening it again edits the same drawing.
        vm.drawOn(1)
        advanceUntilIdle()
        assertEquals(session.id, vm.uiState.value.drawing?.id)
        assertFalse(vm.uiState.value.drawing?.isNew ?: true)
        vm.close()
        vm.removeDrawing(1)
        advanceUntilIdle()
        assertEquals(ImageToken(photo, ImageLayout.Scrap, "tower"), vm.tokens().single())
        assertEquals(listOf(session.id), drawingStore.deleted)
        assertTrue(drawings.drawings.isEmpty())
        assertEquals(setOf(photo), refs.refs.keys)
    }

    @Test fun withdrawingANewDrawingPutsEverythingBack() = runTest(dispatcher) {
        val vm = editor()
        vm.onBodyChange(TextFieldValue("text", TextRange(4)))
        vm.drawBlank(night = false)
        val session = requireNotNull(vm.uiState.value.drawing)
        draw(vm)
        vm.drawingWithdrawn(session)
        vm.close()
        advanceUntilIdle()
        assertEquals("text", vm.uiState.value.body.text)
        assertEquals("text", drafts.drafts.value.values.single().body)
        assertTrue(drawings.drawings.isEmpty() && refs.refs.isEmpty())
    }

    @Test fun drawingOnTheCoverReturnsToTheSheetAndCanBeRemoved() = runTest(dispatcher) {
        images.succeedWith(1)
        val photo = (images.nextResult() as ImportImageResult.Success).image.id
        val entry = entries.create(io.github.akileshd.communis.domain.model.EntryContent("T", "b", LocalDate.of(2026, 12, 1), coverImageId = photo, accentColor = 1), null)
        val vm = vm(SavedStateHandle(mapOf(EditorViewModel.ARG_ENTRY_ID to entry.id))).also { advanceUntilIdle() }
        vm.onSaveClick()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.coverIsDrawing)
        vm.drawOnCover()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.showCoverSheet)
        assertEquals(photo, vm.uiState.value.drawing?.baseImageId)
        draw(vm)
        val first = requireNotNull(vm.uiState.value.cover).imageId
        // Stored again (ON_STOP, then Done): the cover follows the new render.
        draw(vm, strokes = 2)
        val render = requireNotNull(vm.uiState.value.cover).imageId
        assertTrue(render != first && render in refs.refs)
        vm.close()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showCoverSheet && vm.uiState.value.coverIsDrawing)
        assertEquals(0, vm.uiState.value.imageCount)
        vm.removeCoverDrawing()
        advanceUntilIdle()
        assertEquals(photo, vm.uiState.value.cover?.imageId)
        assertEquals(BASE_ACCENT, vm.uiState.value.cover?.accentColor)
        assertFalse(vm.uiState.value.coverIsDrawing)
        assertTrue(drawings.drawings.isEmpty())
        assertEquals(setOf(photo), refs.refs.keys)
    }

    @Test fun noBlankPageWhenTheEntryIsFull() = runTest(dispatcher) {
        val vm = editor()
        vm.addImages(List(ImageLimit.PER_ENTRY) { "content://p/$it" })
        advanceUntilIdle()
        vm.drawBlank(night = true)
        assertNull(vm.uiState.value.drawing)
        assertEquals(EditorError.ImageLimitReached, vm.uiState.value.error)
        // Drawing on one that is already there is fine.
        vm.drawOn(1)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.drawing != null)
    }

    @Test fun discardingTheDraftTakesItsDrawingsAlong() = runTest(dispatcher) {
        val vm = editor()
        vm.drawBlank(night = true)
        val id = requireNotNull(vm.uiState.value.drawing).id
        draw(vm)
        vm.close()
        vm.onDiscardDraft()
        advanceUntilIdle()
        assertEquals(listOf(id), drawingStore.deleted)
        assertTrue(refs.refs.isEmpty() && drawings.drawings.isEmpty())
    }
}
