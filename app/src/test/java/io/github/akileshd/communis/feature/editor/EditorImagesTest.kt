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
/** Inline images in the editor (DECISIONS.md #136–#140) with fakes. */
class EditorImagesTest {
    private val dispatcher = StandardTestDispatcher()
    private val entries = FakeEntryRepository()
    private val folders = FakeFolderRepository().also { entries.folders = it }
    private val drafts = FakeDraftRepository().also { entries.drafts = it }
    private val refs = FakeImageRefRepository().apply {
        // A picture is in use while the stored draft's body names it.
        referenced = { id -> drafts.drafts.value.values.any { id in BodyTokens.imageIds(it.body) } }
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

    private fun TestScope.vm(entryId: String? = null, draftId: String? = null, shareKey: String? = null) = EditorViewModel(
        SavedStateHandle(
            mapOf(EditorViewModel.ARG_ENTRY_ID to entryId, EditorViewModel.ARG_DRAFT_ID to draftId, EditorViewModel.ARG_SHARE_KEY to shareKey),
        ),
        entries, drafts, folders, SaveEntry(entries, refs, images, audioStore, drawingStore), images, refs, shares, audioRepo, audioStore, drawingStore, camera, drawings, diaries, { "editor-${ids++}" }, clock, zone, appScope,
    ).also { advanceUntilIdle() }

    private fun uris(n: Int) = List(n) { "content://media/picker/0/$it" }

    private fun EditorViewModel.tokens() = BodyTokens.images(uiState.value.body.text)

    private fun EditorViewModel.imageIndex(n: Int) =
        uiState.value.pieces.withIndex().filter { it.value is BodyPieces.Piece.Image }[n].index

    @Test fun pickedImagesLandAtTheCursorInOrderAndAreStored() = runTest(dispatcher) {
        val vm = vm()
        vm.onBodyChange(TextFieldValue("before after", TextRange(6)))
        vm.addImages(uris(2))
        advanceUntilIdle()
        val t = vm.tokens()
        assertEquals(2, t.size)
        assertTrue(t.all { it.layout == ImageLayout.Auto && it.caption == null })
        assertEquals("before\n${BodyTokens.imageToken(t[0])}\n${BodyTokens.imageToken(t[1])}\n after", vm.uiState.value.body.text)
        assertEquals(vm.uiState.value.body.text, drafts.drafts.value.values.single().body)
        assertEquals(0, vm.uiState.value.addingInline)
        // Resolved for drawing.
        refs.changes.value++
        advanceUntilIdle()
        assertEquals(t.map { it.id }.toSet(), vm.uiState.value.images.keys)
    }

    @Test fun focusingAnotherPieceAtItsEndMovesTheInsertPoint() = runTest(dispatcher) {
        val vm = vm()
        vm.onBodyChange(TextFieldValue("one", TextRange(3)))
        vm.addImages(uris(1))
        advanceUntilIdle()
        // Now: "one" | image | "". Type in the last piece, then focus the first one at its end.
        vm.onPieceChange(2, TextFieldValue("three", TextRange(5)))
        vm.onPieceFocused(0, TextRange(3))
        assertEquals(0, vm.uiState.value.activePiece)
        // Focus the last piece at its very end (the cursor the editor already assumed): it becomes active.
        vm.onPieceFocused(2, TextRange(5))
        vm.addImages(uris(1))
        advanceUntilIdle()
        val pieces = vm.uiState.value.pieces
        assertEquals(BodyPieces.Piece.Text("three"), pieces[2])
        assertTrue(pieces[3] is BodyPieces.Piece.Image)
    }

    @Test fun twelveFitAndTheThirteenthIsRefused() = runTest(dispatcher) {
        val vm = vm()
        vm.addImages(uris(11))
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.imagesLeft)
        vm.addImages(uris(3))
        advanceUntilIdle()
        assertEquals(ImageLimit.PER_ENTRY, vm.uiState.value.imageCount)
        assertEquals(EditorError.ImageLimitReached, vm.uiState.value.error)
        vm.onErrorShown()
        val before = refs.refs.size
        vm.addImages(uris(1))
        advanceUntilIdle()
        assertEquals(ImageLimit.PER_ENTRY, vm.uiState.value.imageCount)
        assertEquals(EditorError.ImageLimitReached, vm.uiState.value.error)
        // Nothing was even imported.
        assertEquals(before, refs.refs.size)
    }

    @Test fun failedImportShowsTheReasonAndPlacesTheRest() = runTest(dispatcher) {
        val vm = vm()
        var n = 0
        val ok = images.nextResult
        images.nextResult = { if (n++ == 1) ImportImageResult.Unsupported else ok() }
        vm.addImages(uris(3))
        advanceUntilIdle()
        assertEquals(2, vm.tokens().size)
        assertEquals(EditorError.ImageUnsupported, vm.uiState.value.error)
    }

    @Test fun layoutAndCaptionChangeTheTokenAndAutosave() = runTest(dispatcher) {
        val vm = vm()
        vm.addImages(uris(1))
        advanceUntilIdle()
        val i = vm.imageIndex(0)
        vm.selectImage(i)
        assertEquals(i, vm.uiState.value.selectedImage)
        vm.setImageLayout(i, ImageLayout.WrapLeft)
        vm.setImageCaption(i, "  the | tower ]] \n here ")
        advanceUntilIdle()
        val t = vm.tokens().single()
        assertEquals(ImageLayout.WrapLeft, t.layout)
        assertEquals("the | tower ]] here", t.caption)
        assertEquals(vm.uiState.value.body.text, drafts.drafts.value.values.single().body)
        vm.setImageCaption(i, "   ")
        assertEquals(null, vm.tokens().single().caption)
        // Tapping the selected one again hides its chips.
        vm.selectImage(i)
        assertNull(vm.uiState.value.selectedImage)
    }

    @Test fun moveKeepsTheSelectionOnTheMovedImage() = runTest(dispatcher) {
        val vm = vm()
        vm.onBodyChange(TextFieldValue("one\ntwo", TextRange(7)))
        vm.addImages(uris(1))
        advanceUntilIdle()
        val id = vm.tokens().single().id
        vm.moveImage(vm.imageIndex(0), up = true)
        assertEquals("one\n${BodyTokens.imageToken(ImageToken(id))}\ntwo", vm.uiState.value.body.text)
        val sel = requireNotNull(vm.uiState.value.selectedImage)
        assertEquals(id, (vm.uiState.value.pieces[sel] as BodyPieces.Piece.Image).token.id)
    }

    @Test fun removeTakesItOutAndDeletesTheUnusedFile() = runTest(dispatcher) {
        val vm = vm()
        vm.onBodyChange(TextFieldValue("text", TextRange(4)))
        vm.addImages(uris(1))
        advanceUntilIdle()
        val id = vm.tokens().single().id
        vm.removeImage(vm.imageIndex(0))
        advanceUntilIdle()
        assertEquals("text", vm.uiState.value.body.text)
        assertEquals("text", drafts.drafts.value.values.single().body)
        assertEquals(listOf(id), images.deleted)
        assertFalse(id in refs.refs)
    }

    @Test fun discardingTheDraftDeletesItsImages() = runTest(dispatcher) {
        val vm = vm()
        vm.addImages(uris(2))
        advanceUntilIdle()
        val ids = vm.tokens().map { it.id }
        vm.onDiscardDraft()
        advanceUntilIdle()
        assertTrue(drafts.drafts.value.isEmpty())
        assertEquals(ids.toSet(), images.deleted.toSet())
    }

    @Test fun imagesArrivingAfterTheEditorClosedAreDropped() = runTest(dispatcher) {
        val vm = vm()
        vm.onTitleChange("t")
        vm.addImages(uris(1))
        vm.onDiscardDraft()
        advanceUntilIdle()
        assertEquals(1, images.deleted.size)
        assertTrue(drafts.drafts.value.isEmpty())
    }
}
