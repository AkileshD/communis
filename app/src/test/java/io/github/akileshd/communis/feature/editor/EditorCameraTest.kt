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
import io.github.akileshd.communis.feature.editor.ui.CaptureTarget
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
/** The camera button (DECISIONS.md #141) with fakes: inline, as cover, every failure, process death. */
class EditorCameraTest {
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

    private fun TestScope.vm(handle: SavedStateHandle = SavedStateHandle()) = EditorViewModel(
        handle, entries, drafts, folders, SaveEntry(entries, refs, images, audioStore, drawingStore), images, refs, shares, audioRepo, audioStore, drawingStore, camera, drawings, diaries,
        { "editor-${ids++}" }, clock, zone, appScope,
    )

    /** The camera app writes [bytes] into the URI's file and returns OK. */
    private fun shoot(uri: String?, bytes: ByteArray = byteArrayOf(1, 2, 3)) =
        camera.fileFor(requireNotNull(uri).substringAfterLast('/')).writeBytes(bytes)

    private fun noTempLeft() = assertFalse(camera.fileFor("capture-0.jpg").exists())

    @Test fun aPhotoLandsInlineAtTheCursorAndTheTempFileGoes() = runTest(dispatcher) {
        val vm = vm().also { advanceUntilIdle() }
        vm.onBodyChange(TextFieldValue("before\nafter", TextRange(6)))
        shoot(vm.prepareCapture(CaptureTarget.Inline))
        vm.onCaptureResult(taken = true)
        advanceUntilIdle()
        val token = BodyTokens.images(vm.uiState.value.body.text).single()
        assertEquals("before\n${BodyTokens.imageToken(token)}\nafter", vm.uiState.value.body.text)
        assertNull(vm.uiState.value.error)
        assertNull(vm.uiState.value.cover)
        noTempLeft()
    }

    @Test fun cancellingSaysNothingAndDeletesTheTempFile() = runTest(dispatcher) {
        val vm = vm().also { advanceUntilIdle() }
        requireNotNull(vm.prepareCapture(CaptureTarget.Inline))
        vm.onCaptureResult(taken = false)
        advanceUntilIdle()
        assertNull(vm.uiState.value.error)
        assertEquals("", vm.uiState.value.body.text)
        noTempLeft()
    }

    @Test fun anEmptyOrBrokenPhotoShowsTheCameraErrorAndDeletesTheTempFile() = runTest(dispatcher) {
        val vm = vm().also { advanceUntilIdle() }
        vm.prepareCapture(CaptureTarget.Inline)
        vm.onCaptureResult(taken = true) // OK, but nothing was written
        advanceUntilIdle()
        assertEquals(EditorError.CameraFailed, vm.uiState.value.error)
        assertTrue(images.importedFiles.isEmpty())
        vm.onErrorShown()
        images.importFileResult = { ImportImageResult.Unsupported }
        shoot(vm.prepareCapture(CaptureTarget.Inline))
        vm.onCaptureResult(taken = true)
        advanceUntilIdle()
        assertEquals(EditorError.CameraFailed, vm.uiState.value.error)
        assertEquals(listOf("capture-0.jpg", "capture-1.jpg"), camera.deleted)
    }

    @Test fun aCoverPhotoBecomesTheCoverAndSaves() = runTest(dispatcher) {
        val vm = vm().also { advanceUntilIdle() }
        vm.onTitleChange("Lighthouse")
        shoot(vm.prepareCapture(CaptureTarget.Cover))
        vm.onCaptureResult(taken = true)
        advanceUntilIdle()
        val saved = entries.entries.value.values.single()
        assertEquals("Lighthouse", saved.title)
        assertEquals(images.importedFiles.size, 1)
        assertTrue(saved.coverImageId in refs.refs)
        assertEquals(saved.id, vm.uiState.value.savedEntryId)
        assertEquals(0, BodyTokens.imageCount(saved.body))
        noTempLeft()
    }

    @Test fun theEditorComesBackAfterProcessDeathBehindTheCamera() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val first = vm(handle).also { advanceUntilIdle() }
        first.onTitleChange("Walk")
        first.onBodyChange(TextFieldValue("one\ntwo", TextRange(3)))
        // Not autosaved yet: preparing the capture stores the draft.
        val uri = first.prepareCapture(CaptureTarget.Inline)
        assertEquals(1, drafts.drafts.value.size)
        shoot(uri)
        // A new process: only the saved state survives, and the result comes before the draft is loaded.
        val second = vm(SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) }))
        second.onCaptureResult(taken = true)
        advanceUntilIdle()
        val token = BodyTokens.images(second.uiState.value.body.text).single()
        assertEquals("Walk", second.uiState.value.title)
        assertEquals("one\n${BodyTokens.imageToken(token)}\ntwo", second.uiState.value.body.text)
        assertEquals(1, drafts.drafts.value.size)
        noTempLeft()
    }

    @Test fun noCaptureWhenTheEntryIsFullOrTheFileCantBeMade() = runTest(dispatcher) {
        val vm = vm().also { advanceUntilIdle() }
        vm.addImages(List(ImageLimit.PER_ENTRY) { "content://p/$it" })
        advanceUntilIdle()
        assertNull(vm.prepareCapture(CaptureTarget.Inline))
        assertEquals(EditorError.ImageLimitReached, vm.uiState.value.error)
        // The cover doesn't count (#138).
        assertTrue(vm.prepareCapture(CaptureTarget.Cover) != null)
        vm.onCameraUnavailable()
        advanceUntilIdle()
        assertEquals(EditorError.CameraUnavailable, vm.uiState.value.error)
        noTempLeft()
        camera.failCreate = true
        assertNull(vm.prepareCapture(CaptureTarget.Cover))
        assertEquals(EditorError.CameraFailed, vm.uiState.value.error)
    }

    @Test fun reopenedDraftsStartWithTheCursorAtTheVeryEnd() = runTest(dispatcher) {
        val first = vm().also { advanceUntilIdle() }
        first.onBodyChange(TextFieldValue("one", TextRange(3)))
        first.addImages(listOf("content://p/1"))
        advanceUntilIdle()
        first.onPieceChange(2, TextFieldValue("end", TextRange(3)))
        advanceUntilIdle()
        val again = vm(SavedStateHandle(mapOf(EditorViewModel.ARG_DRAFT_ID to drafts.drafts.value.keys.single()))).also { advanceUntilIdle() }
        assertEquals(2, again.uiState.value.activePiece)
        assertEquals(TextRange(3), again.uiState.value.body.selection)
    }
}
