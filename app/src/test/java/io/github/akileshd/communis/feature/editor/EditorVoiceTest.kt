package io.github.akileshd.communis.feature.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import io.github.akileshd.communis.core.storage.audio.AudioImportResult
import io.github.akileshd.communis.core.storage.audio.AudioRejection
import io.github.akileshd.communis.domain.model.AudioSource
import io.github.akileshd.communis.domain.model.NewAudioRef
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.feature.editor.domain.SaveEntry
import io.github.akileshd.communis.feature.editor.ui.EditorError
import io.github.akileshd.communis.feature.editor.ui.EditorViewModel
import io.github.akileshd.communis.feature.share.IncomingShareViewModel
import io.github.akileshd.communis.feature.share.PendingShareHolder
import io.github.akileshd.communis.feature.share.ShareKind
import io.github.akileshd.communis.testing.FakeAudioRepository
import io.github.akileshd.communis.testing.FakeAudioStore
import io.github.akileshd.communis.testing.FakeCameraFiles
import io.github.akileshd.communis.testing.FakeDrawingRepository
import io.github.akileshd.communis.testing.FakeDrawingStore
import io.github.akileshd.communis.testing.FakeDraftRepository
import io.github.akileshd.communis.testing.FakeEntryRepository
import io.github.akileshd.communis.testing.FakeFolderRepository
import io.github.akileshd.communis.testing.FakeImageRefRepository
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
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Voice notes in the editor body and shared audio (DECISIONS.md #124, #126). */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorVoiceTest {
    private val dispatcher = StandardTestDispatcher()
    private val appScope = CoroutineScope(dispatcher + SupervisorJob())
    private val entries = FakeEntryRepository()
    private val folders = FakeFolderRepository().also { entries.folders = it }
    private val drafts = FakeDraftRepository().also { entries.drafts = it }
    private val refs = FakeImageRefRepository()
    private val images = FakeImageStore(refs)
    private val audioRepo = FakeAudioRepository().apply {
        referenced = { id ->
            val token = BodyTokens.voiceToken(id)
            entries.entries.value.values.any { token in it.body } || drafts.drafts.value.values.any { token in it.body }
        }
    }
    private val audioStore = FakeAudioStore(audioRepo)
    private val drawingStore = FakeDrawingStore()
    private val drawings = FakeDrawingRepository(refs)
    private val diaries = io.github.akileshd.communis.testing.FakeDiaryRepository(entries)
    private val camera = FakeCameraFiles(java.nio.file.Files.createTempDirectory("camera").toFile().apply { deleteOnExit() })
    private val shares = PendingShareHolder(appScope)
    private val tmp: File = Files.createTempDirectory("voice").toFile()
    private var ids = 0

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() {
        appScope.cancel()
        Dispatchers.resetMain()
        tmp.deleteRecursively()
    }

    private fun TestScope.vm(shareKey: String? = null) = EditorViewModel(
        SavedStateHandle(mapOf(EditorViewModel.ARG_SHARE_KEY to shareKey)), entries, drafts, folders, SaveEntry(entries, refs, images, audioStore, drawingStore),
        images, refs, shares, audioRepo, audioStore, drawingStore, camera, drawings, diaries, { "key-${ids++}" }, Clock.fixed(T0, ZoneOffset.UTC), ZoneId.of("UTC"), appScope,
    ).also { advanceUntilIdle() }

    private suspend fun newAudio(): String = audioRepo.add(NewAudioRef("audio/mp4", 1, 20_000, listOf(1), AudioSource.RECORDED), emptyList()).id

    private fun TestScope.sharedAudio(): EditorViewModel {
        val file = File(tmp, "pending-${ids++}").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        shares.hold(file, ShareKind.Audio)
        val key = IncomingShareViewModel(shares) { "share-${ids++}" }.route()
        val vm = vm(shareKey = key)
        assertEquals(file, audioStore.imported.last())
        assertTrue("audio never goes to the image store", images.importedFiles.isEmpty())
        return vm
    }

    @Test fun recordedNoteGoesAtTheCursorOnItsOwnLine() = runTest(dispatcher) {
        val vm = vm()
        val id = newAudio()
        vm.onBodyChange(TextFieldValue("hello world", TextRange(5)))
        vm.insertVoice(id)
        val s = vm.uiState.value
        assertEquals("hello\n[[voice:$id]]\n world", s.body.text)
        assertEquals(2, s.activePiece)
        vm.onPieceChange(2, TextFieldValue(" world, again", TextRange(13)))
        assertEquals("hello\n[[voice:$id]]\n world, again", vm.uiState.value.body.text)
        advanceUntilIdle()
        assertEquals(vm.uiState.value.body.text, drafts.drafts.value.values.single().body)
    }

    @Test fun formattingAppliesInsideTheActivePiece() = runTest(dispatcher) {
        val vm = vm()
        val id = newAudio()
        vm.onBodyChange(TextFieldValue("before", TextRange(6)))
        vm.insertVoice(id)
        vm.onPieceChange(2, TextFieldValue("after", TextRange(0, 5)))
        vm.onFormat(io.github.akileshd.communis.feature.editor.ui.FormatAction.Bold)
        assertEquals("before\n[[voice:$id]]\n**after**", vm.uiState.value.body.text)
    }

    @Test fun deletingANoteRemovesTheTokenAndTheUnusedAudio() = runTest(dispatcher) {
        val vm = vm()
        val id = newAudio()
        vm.onBodyChange(TextFieldValue("a", TextRange(1)))
        vm.insertVoice(id)
        vm.onPieceChange(2, TextFieldValue("b"))
        advanceUntilIdle()
        vm.removeVoice(id)
        advanceUntilIdle()
        assertEquals("a\nb", vm.uiState.value.body.text)
        assertEquals("a\nb", drafts.drafts.value.values.single().body)
        assertFalse(audioRepo.refs.containsKey(id))
        assertEquals(listOf(id), audioStore.deleted)
    }

    @Test fun discardingTheDraftDiscardsItsVoiceNotes() = runTest(dispatcher) {
        val vm = vm()
        val id = newAudio()
        vm.onBodyChange(TextFieldValue("x", TextRange(1)))
        vm.insertVoice(id)
        advanceUntilIdle()
        vm.onDiscardDraft()
        advanceUntilIdle()
        assertEquals(listOf(id), audioStore.deleted)
    }

    @Test fun sharedAudioLandsAtTheTopOfANewEntry() = runTest(dispatcher) {
        audioStore.importResult = { AudioImportResult.Success(audioRepo.add(NewAudioRef("audio/mp4", 1, 60_000, listOf(3), AudioSource.SHARED), emptyList())) }
        val vm = sharedAudio()
        val s = vm.uiState.value
        val id = audioRepo.refs.keys.single()
        assertEquals("[[voice:$id]]", s.body.text)
        assertEquals(2, s.activePiece)
        assertNull(s.audioImportProgress)
        assertEquals(s.body.text, drafts.drafts.value.values.single().body)
        assertTrue("Discard draft is offered", s.hasDraft)
    }

    @Test fun refusedAudioSaysWhyAndLeavesTheBody() = runTest(dispatcher) {
        val cases = mapOf(
            AudioRejection.NotAudio to EditorError.AudioNotAudio,
            AudioRejection.TooLarge to EditorError.AudioTooLarge,
            AudioRejection.TooLong to EditorError.AudioTooLong,
            AudioRejection.TooShort to EditorError.AudioTooShort,
            AudioRejection.Unreadable to EditorError.AudioUnreadable,
        )
        cases.forEach { (why, error) ->
            audioStore.importResult = { AudioImportResult.Refused(why) }
            val vm = sharedAudio()
            assertEquals(error, vm.uiState.value.error)
            assertEquals("", vm.uiState.value.body.text)
        }
        assertTrue(drafts.drafts.value.isEmpty())
    }

    @Test fun importShowsProgressBlocksSaveAndCanBeCancelled() = runTest(dispatcher) {
        audioStore.importResult = { awaitCancellation() }
        val file = File(tmp, "pending").apply { writeBytes(byteArrayOf(1)) }
        shares.hold(file, ShareKind.Audio)
        val vm = vm(shareKey = IncomingShareViewModel(shares) { "k" }.route())
        vm.onTitleChange("Voice memo")
        runCurrent()
        assertEquals(0.5f, vm.uiState.value.audioImportProgress)
        assertFalse(vm.uiState.value.canSave)
        vm.cancelAudioImport()
        advanceUntilIdle()
        assertNull(vm.uiState.value.audioImportProgress)
        assertTrue(vm.uiState.value.canSave)
        assertFalse(vm.uiState.value.body.text.contains("[[voice:"))
    }
}
