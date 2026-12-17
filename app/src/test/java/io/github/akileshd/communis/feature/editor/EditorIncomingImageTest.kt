package io.github.akileshd.communis.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import io.github.akileshd.communis.core.storage.ImportImageResult
import io.github.akileshd.communis.domain.model.DraftCover
import io.github.akileshd.communis.feature.editor.domain.CoverChoice
import io.github.akileshd.communis.feature.editor.domain.SaveEntry
import io.github.akileshd.communis.feature.editor.ui.EditorError
import io.github.akileshd.communis.feature.editor.ui.EditorViewModel
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.feature.share.IncomingShareViewModel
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
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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

/** Share into communis, paste/keyboard images and "Find on the web" in the editor (DECISIONS.md #110-#112). */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorIncomingImageTest {
    private val dispatcher = StandardTestDispatcher()
    private val appScope = CoroutineScope(dispatcher + SupervisorJob())
    private val entries = FakeEntryRepository()
    private val folders = FakeFolderRepository().also { entries.folders = it }
    private val drafts = FakeDraftRepository().also { entries.drafts = it }
    private val refs = FakeImageRefRepository().apply {
        referenced = { id ->
            entries.entries.value.values.any { it.coverImageId == id } || drafts.drafts.value.values.any { it.cover?.imageId == id }
        }
    }
    private val images = FakeImageStore(refs).apply { succeedWith(ACCENT) }
    private val audioRepo = FakeAudioRepository()
    private val audioStore = FakeAudioStore(audioRepo)
    private val drawingStore = FakeDrawingStore()
    private val drawings = FakeDrawingRepository(refs)
    private val diaries = io.github.akileshd.communis.testing.FakeDiaryRepository(entries)
    private val camera = FakeCameraFiles(java.nio.file.Files.createTempDirectory("camera").toFile().apply { deleteOnExit() })
    private val shares = PendingShareHolder(appScope)
    private val tmp: File = Files.createTempDirectory("share").toFile()
    private var ids = 0

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() {
        appScope.cancel()
        Dispatchers.resetMain()
        tmp.deleteRecursively()
    }

    private fun TestScope.vm(shareKey: String? = null, handle: SavedStateHandle = SavedStateHandle(mapOf(EditorViewModel.ARG_SHARE_KEY to shareKey))) =
        EditorViewModel(
            handle, entries, drafts, folders, SaveEntry(entries, refs, images, audioStore, drawingStore), images, refs, shares, audioRepo, audioStore, drawingStore, camera, drawings, diaries, { "key-${ids++}" },
            Clock.fixed(T0, ZoneOffset.UTC), ZoneId.of("UTC"), appScope,
        ).also { advanceUntilIdle() }

    private fun pendingFile(): File = File(tmp, "pending-${ids++}").apply { writeBytes(byteArrayOf(1, 2, 3)) }

    private fun TestScope.sharedEditor(): EditorViewModel {
        val file = pendingFile()
        shares.hold(file)
        val key = IncomingShareViewModel(shares) { "share-key" }.route()
        assertEquals("share-key", key)
        val vm = vm(shareKey = key)
        assertEquals(listOf(file), images.importedFiles)
        assertFalse("the pending file is deleted after import", file.exists())
        return vm
    }

    @Test fun sharedImageBecomesTheCoverAndSurvivesAsADraft() = runTest(dispatcher) {
        val vm = sharedEditor()
        val s = vm.uiState.value
        val cover = assertNotNull(s.cover).let { s.cover!! }
        assertEquals(ACCENT, cover.accentColor)
        assertTrue(s.canKeepCover)
        assertTrue("a cover-only draft is kept for Keep writing", s.hasDraft)
        assertEquals(cover, drafts.drafts.value.values.single().cover)
        assertNull(shares.delivery.value)
    }

    @Test fun keepSavesTheSharedImageAsCover() = runTest(dispatcher) {
        val vm = sharedEditor()
        val cover = vm.uiState.value.cover!!
        vm.onTitleChange("Perfect Days")
        vm.onCoverChosen(CoverChoice.Keep)
        advanceUntilIdle()
        val saved = entries.entries.value.values.single()
        assertEquals(cover.imageId, saved.coverImageId)
        assertEquals(ACCENT, saved.accentColor)
        assertTrue(drafts.drafts.value.isEmpty())
        assertTrue(images.deleted.isEmpty())
    }

    @Test fun designedCoverDropsTheSharedImage() = runTest(dispatcher) {
        val vm = sharedEditor()
        val cover = vm.uiState.value.cover!!
        vm.onTitleChange("Perfect Days")
        vm.onCoverChosen(CoverChoice.Default)
        advanceUntilIdle()
        assertNull(entries.entries.value.values.single().coverImageId)
        assertEquals(listOf(cover.imageId), images.deleted)
        assertFalse(cover.imageId in refs.refs)
    }

    @Test fun discardDeletesTheSharedImage() = runTest(dispatcher) {
        val vm = sharedEditor()
        val cover = vm.uiState.value.cover!!
        vm.onDiscardDraft()
        advanceUntilIdle()
        assertTrue(drafts.drafts.value.isEmpty())
        assertEquals(listOf(cover.imageId), images.deleted)
    }

    @Test fun keyboardImageGoesInlineAtTheCursor() = runTest(dispatcher) {
        val vm = vm()
        vm.onBodyChange(TextFieldValue("Frieren", TextRange(7)))
        vm.onImageReceived("content://com.example.keyboard/image/1")
        advanceUntilIdle()
        // #140: no longer the cover.
        assertNull(vm.uiState.value.cover)
        val token = BodyTokens.images(vm.uiState.value.body.text).single()
        assertEquals("Frieren\n" + BodyTokens.imageToken(token), vm.uiState.value.body.text)
        assertEquals(vm.uiState.value.body.text, drafts.drafts.value.values.single().body)
    }

    @Test fun keyboardImageLeavesAnExistingCoverAlone() = runTest(dispatcher) {
        val vm = sharedEditor()
        val first = vm.uiState.value.cover!!
        vm.onImageReceived("content://com.example.keyboard/image/2")
        advanceUntilIdle()
        assertEquals(first, vm.uiState.value.cover)
        assertEquals(1, BodyTokens.imageCount(vm.uiState.value.body.text))
        assertTrue(images.deleted.isEmpty())
    }

    @Test fun failedImportShowsErrorAndKeepsNoCover() = runTest(dispatcher) {
        images.importFileResult = { ImportImageResult.TooLarge }
        val file = pendingFile()
        shares.hold(file)
        val key = IncomingShareViewModel(shares) { "k" }.route()
        val vm = vm(shareKey = key)
        assertEquals(EditorError.ImageTooLarge, vm.uiState.value.error)
        assertNull(vm.uiState.value.cover)
        assertFalse(file.exists())
        assertTrue(drafts.drafts.value.isEmpty())
    }

    @Test fun findOnTheWebRoutesTheNextShareToTheWaitingEditor() = runTest(dispatcher) {
        val vm = vm()
        vm.onTitleChange("Frieren")
        assertEquals("Frieren", vm.uiState.value.webQuery)
        vm.onWebSearchLaunched()
        assertNotNull(shares.webWaiter.value)

        shares.hold(pendingFile())
        // The shell opens no new editor: the waiting one gets it.
        assertNull(IncomingShareViewModel(shares) { "new-editor" }.route())
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.cover)
        assertNull("waits for one image only", shares.webWaiter.value)

        shares.hold(pendingFile())
        assertEquals("new-editor", IncomingShareViewModel(shares) { "new-editor" }.route())
    }

    @Test fun webWaitingSurvivesProcessDeath() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        vm(handle = handle).onWebSearchLaunched()
        val fresh = PendingShareHolder(appScope)
        // A new process: new holder, the editor is recreated from its saved state.
        EditorViewModel(
            handle, entries, drafts, folders, SaveEntry(entries, refs, images, audioStore, drawingStore), images, refs, fresh, audioRepo, audioStore, drawingStore, camera, drawings, diaries, { "unused" },
            Clock.fixed(T0, ZoneOffset.UTC), ZoneId.of("UTC"), appScope,
        )
        assertNotNull(fresh.webWaiter.value)
    }

    @Test fun webQueryFallsBackToTheFirstBodyLine() = runTest(dispatcher) {
        val vm = vm()
        vm.onBodyChange(TextFieldValue("\n> **Perfect** Days\nmore", TextRange(0)))
        assertEquals("Perfect Days", vm.uiState.value.webQuery)
    }

    @Test fun draftCoverIsRestoredOnResume() = runTest(dispatcher) {
        val first = sharedEditor()
        val draftId = drafts.drafts.value.keys.single()
        val cover: DraftCover = first.uiState.value.cover!!
        val resumed = vm(handle = SavedStateHandle(mapOf(EditorViewModel.ARG_DRAFT_ID to draftId)))
        assertEquals(cover, resumed.uiState.value.cover)
        assertTrue(resumed.uiState.value.canKeepCover)
    }

    private companion object {
        const val ACCENT = 0x112233
    }
}
