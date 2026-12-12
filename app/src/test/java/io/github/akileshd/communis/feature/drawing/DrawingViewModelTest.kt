package io.github.akileshd.communis.feature.drawing

import io.github.akileshd.communis.core.designsystem.DrawingColors
import io.github.akileshd.communis.domain.model.DrawPage
import io.github.akileshd.communis.domain.model.DrawingContent
import io.github.akileshd.communis.domain.model.Stroke
import io.github.akileshd.communis.feature.drawing.domain.DrawingHost
import io.github.akileshd.communis.feature.drawing.domain.DrawingSession
import io.github.akileshd.communis.feature.drawing.domain.SaveDrawing
import io.github.akileshd.communis.feature.drawing.domain.SavedDrawing
import io.github.akileshd.communis.feature.drawing.ui.BrushSize
import io.github.akileshd.communis.feature.drawing.ui.DrawingError
import io.github.akileshd.communis.feature.drawing.ui.DrawingViewModel
import io.github.akileshd.communis.testing.FakeDrawingRenderer
import io.github.akileshd.communis.testing.FakeDrawingRepository
import io.github.akileshd.communis.testing.FakeDrawingStore
import io.github.akileshd.communis.testing.FakeImageRefRepository
import io.github.akileshd.communis.testing.FakeImageStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Drawing: steps, Done, the `ON_STOP` commit, discard and failures (DECISIONS.md #142, #143). */
@OptIn(ExperimentalCoroutinesApi::class)
class DrawingViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val appScope = CoroutineScope(dispatcher + SupervisorJob())
    private val refs = FakeImageRefRepository()
    private val images = FakeImageStore(refs).apply { succeedWith(5) }
    private val drawings = FakeDrawingRepository(refs)
    private val files = FakeDrawingStore()
    private val renderer = FakeDrawingRenderer()
    private val host = object : DrawingHost {
        val saved = mutableListOf<SavedDrawing>()
        var withdrawn = 0
        var closed = 0
        override suspend fun drawingSaved(session: DrawingSession, saved: SavedDrawing) {
            this.saved += saved
        }
        override suspend fun drawingWithdrawn(session: DrawingSession) {
            withdrawn++
        }
        override fun drawingClosed(session: DrawingSession) {
            closed++
        }
    }
    private val vm = DrawingViewModel(SaveDrawing(drawings, files, renderer, images, refs), files, appScope)
    private val new = DrawingSession("d1", isNew = true, DrawPage.Paper, 0.75f)
    private val line = floatArrayOf(0.1f, 0.1f, 0.5f, 0.5f)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() {
        appScope.cancel()
        Dispatchers.resetMain()
    }

    @Test fun strokesUseTheChosenBrushAndColourAndCanBeUndone() = runTest(dispatcher) {
        vm.open(new, host)
        assertEquals(DrawingColors.INK, vm.uiState.value.color)
        vm.addStroke(line)
        vm.selectBrush(BrushSize.Bold)
        vm.selectEraser()
        vm.selectColor(4)
        assertFalse(vm.uiState.value.erasing)
        vm.addStroke(line)
        assertEquals(listOf(Stroke(0, BrushSize.Medium.width, line), Stroke(4, BrushSize.Bold.width, line)), vm.uiState.value.strokes)
        vm.undo()
        assertEquals(1, vm.uiState.value.strokes.size)
        assertTrue(vm.uiState.value.canRedo)
        vm.redo()
        vm.setErased(emptyList())
        assertTrue(vm.uiState.value.strokes.isEmpty())
        vm.undo()
        assertEquals(2, vm.uiState.value.strokes.size)
    }

    @Test fun doneStoresTheDrawingAndCloses() = runTest(dispatcher) {
        vm.open(new, host)
        vm.addStroke(line)
        vm.onDone()
        assertTrue(vm.uiState.value.isSaving)
        advanceUntilIdle()
        assertEquals("d1", host.saved.single().id)
        assertEquals(1, host.closed)
        assertEquals(1, drawings.drawings.getValue("d1").strokeCount)
        assertEquals(DrawPage.Paper, files.contents.getValue("d1").page)
        assertNull(vm.uiState.value.session)
    }

    @Test fun doneWithoutAStrokeMakesNoDrawing() = runTest(dispatcher) {
        vm.open(new, host)
        vm.onDone()
        advanceUntilIdle()
        assertEquals(1, host.closed)
        assertTrue(host.saved.isEmpty() && drawings.drawings.isEmpty())
    }

    @Test fun goingToTheBackgroundCommitsTheDrawingAsItIs() = runTest(dispatcher) {
        vm.open(new, host)
        vm.addStroke(line)
        vm.onStop()
        advanceUntilIdle()
        assertEquals(1, host.saved.size)
        assertEquals(1, files.contents.getValue("d1").strokes.size)
        // Still open; nothing new, so nothing is stored twice.
        assertEquals(0, host.closed)
        vm.onStop()
        advanceUntilIdle()
        assertEquals(1, host.saved.size)
        // More strokes, then Done: the same drawing, a new render.
        val first = host.saved.single().renderImageId
        vm.addStroke(line)
        vm.onDone()
        advanceUntilIdle()
        assertEquals(listOf("d1", "d1"), host.saved.map { it.id })
        assertEquals(1, drawings.drawings.size)
        assertEquals(listOf(first), images.deleted)
        assertEquals(1, host.closed)
    }

    @Test fun discardAfterABackgroundCommitWithdrawsANewDrawing() = runTest(dispatcher) {
        vm.open(new, host)
        vm.addStroke(line)
        vm.onStop()
        advanceUntilIdle()
        vm.onDiscard()
        advanceUntilIdle()
        assertEquals(1, host.withdrawn)
        assertEquals(1, host.closed)
    }

    @Test fun discardPutsAnEditedDrawingBackToHowItWas() = runTest(dispatcher) {
        val before = listOf(Stroke(1, 0.01f, line))
        files.contents["d2"] = DrawingContent(DrawPage.Night, before)
        images.succeedWith(5)
        val ref = (images.nextResult() as io.github.akileshd.communis.core.storage.ImportImageResult.Success).image
        drawings.create("d2", null, ref.id, 0.75f, 1)
        val edit = DrawingSession("d2", isNew = false, DrawPage.Image, 0.75f)
        vm.open(edit, host)
        advanceUntilIdle()
        assertEquals(DrawPage.Night, vm.uiState.value.page)
        assertEquals(before, vm.uiState.value.strokes)
        assertFalse(vm.uiState.value.changed)
        vm.addStroke(line)
        assertTrue(vm.uiState.value.changed)
        vm.onStop()
        advanceUntilIdle()
        assertEquals(2, files.contents.getValue("d2").strokes.size)
        vm.onDiscard()
        advanceUntilIdle()
        assertEquals(before, files.contents.getValue("d2").strokes)
        assertEquals(0, host.withdrawn)
        // The host knows the render that is on disk now.
        assertEquals(drawings.drawings.getValue("d2").renderImageId, host.saved.last().renderImageId)
    }

    @Test fun aFailedSaveKeepsTheScreenOpenAndLeavesNothingBehind() = runTest(dispatcher) {
        vm.open(new, host)
        vm.addStroke(line)
        files.failWrites = true
        vm.onDone()
        advanceUntilIdle()
        assertEquals(DrawingError.SaveFailed, vm.uiState.value.error)
        assertEquals(0, host.closed)
        assertEquals(1, vm.uiState.value.strokes.size)
        assertTrue(drawings.drawings.isEmpty() && refs.refs.isEmpty())
        vm.onErrorShown()
        files.failWrites = false
        renderer.fail = true
        vm.onDone()
        advanceUntilIdle()
        assertEquals(DrawingError.SaveFailed, vm.uiState.value.error)
        renderer.fail = false
        vm.onErrorShown()
        vm.onDone()
        advanceUntilIdle()
        assertEquals(1, host.closed)
    }

    @Test fun anUnreadableStrokesFileClosesWithAMessageInsteadOfOverwriting() = runTest(dispatcher) {
        vm.open(DrawingSession("gone", isNew = false, DrawPage.Image, 1f), host)
        advanceUntilIdle()
        assertEquals(DrawingError.OpenFailed, vm.uiState.value.error)
        vm.addStroke(line)
        vm.onStop()
        vm.onErrorShown()
        advanceUntilIdle()
        assertEquals(1, host.closed)
        assertTrue(host.saved.isEmpty() && files.contents.isEmpty())
    }
}
