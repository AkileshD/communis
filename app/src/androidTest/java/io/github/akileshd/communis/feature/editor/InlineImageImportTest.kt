package io.github.akileshd.communis.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.MutableClock
import io.github.akileshd.communis.core.database.SandboxContext
import io.github.akileshd.communis.core.database.inMemoryEncryptedDb
import io.github.akileshd.communis.core.database.repository.RoomAudioRepository
import io.github.akileshd.communis.core.database.repository.RoomDraftRepository
import io.github.akileshd.communis.core.database.repository.RoomDrawingRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomFolderRepository
import io.github.akileshd.communis.core.database.repository.RoomImageRefRepository
import io.github.akileshd.communis.core.storage.AppImageStore
import io.github.akileshd.communis.core.storage.audio.AppAudioStore
import io.github.akileshd.communis.core.storage.camera.AppCameraFiles
import io.github.akileshd.communis.core.storage.drawing.AppDrawingStore
import io.github.akileshd.communis.domain.model.ImageLimit
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.feature.editor.domain.SaveEntry
import io.github.akileshd.communis.feature.editor.ui.EditorError
import io.github.akileshd.communis.feature.editor.ui.EditorUiState
import io.github.akileshd.communis.feature.editor.ui.EditorViewModel
import io.github.akileshd.communis.feature.share.PendingShareHolder
import io.github.akileshd.communis.feature.share.TestImageProvider
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Inline images end to end through the picker path (DECISIONS.md #136–#139): content URIs from
 * another package (the test APK's provider, generated images only, never the owner's photos)
 * through the real image pipeline into a draft on an encrypted in-memory database, with files in a
 * sandbox. 12 fit, the 13th is refused. The draft is discarded at the end, which deletes every file.
 */
@RunWith(AndroidJUnit4::class)
class InlineImageImportTest {
    private val db = inMemoryEncryptedDb()
    private val clock = MutableClock()
    private val ids = UuidIdGenerator()
    private val sandbox = SandboxContext("inline-images")
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val entries = RoomEntryRepository(db, clock, ids)
    private val drafts = RoomDraftRepository(db, clock, ids)
    private val refs = RoomImageRefRepository(db, clock, ids)
    private val audioRefs = RoomAudioRepository(db, clock, ids)
    private val images = AppImageStore(sandbox, refs, ids, Dispatchers.IO)
    private val audio = AppAudioStore(sandbox, audioRefs, ids, Dispatchers.IO)
    private val drawings = AppDrawingStore(sandbox, Dispatchers.IO)
    private val store = ViewModelStore()

    @After fun tearDown() {
        store.clear()
        appScope.cancel()
        db.close()
        sandbox.delete()
    }

    private suspend fun editor(): EditorViewModel = withContext(Dispatchers.Main) {
        val factory = viewModelFactory {
            initializer {
                EditorViewModel(
                    SavedStateHandle(), entries, drafts, RoomFolderRepository(db, clock, ids), SaveEntry(entries, refs, images, audio, drawings), images, refs,
                    PendingShareHolder(appScope), audioRefs, audio, drawings, AppCameraFiles(sandbox, ids, Dispatchers.IO), RoomDrawingRepository(db, clock), io.github.akileshd.communis.core.database.repository.RoomDiaryRepository(db, clock, ids), ids, clock, ZoneId.of("UTC"), appScope,
                )
            }
        }
        ViewModelProvider.create(store, factory)[EditorViewModel::class]
    }

    private suspend fun EditorViewModel.await(what: String, ok: (EditorUiState) -> Boolean): EditorUiState {
        val end = System.currentTimeMillis() + TIMEOUT_MS
        while (!ok(uiState.value)) {
            check(System.currentTimeMillis() < end) { "timed out waiting for $what: ${uiState.value}" }
            delay(POLL_MS)
        }
        return uiState.value
    }

    private val imagesDir get() = java.io.File(sandbox.filesDir, AppImageStore.IMAGES_DIR)

    @Test fun twelveImportThroughThePickerPathAndTheThirteenthIsRefused() = runBlocking<Unit> {
        val vm = editor()
        vm.await("loaded") { !it.isLoading }
        withContext(Dispatchers.Main) { vm.onTitleChange("Lighthouse") }
        val uri = TestImageProvider.uri(TestImageProvider.VALID).toString()
        withContext(Dispatchers.Main) { vm.addImages(List(ImageLimit.PER_ENTRY) { uri }) }
        val full = vm.await("12 placed") { it.imageCount == ImageLimit.PER_ENTRY && it.addingInline == 0 && it.hasDraft }
        val tokens = BodyTokens.images(full.body.text)
        assertEquals(ImageLimit.PER_ENTRY, tokens.map { it.id }.distinct().size)
        // Stored on the draft, owned through cross-refs, re-encoded files in app-private storage.
        val draft = requireNotNull(drafts.observeLatest().first())
        assertEquals(full.body.text, draft.body)
        assertEquals(tokens.map { it.id }.toSet(), db.imageRefDao().imageIdsForDraft(draft.id).toSet())
        tokens.forEach { t ->
            val ref = requireNotNull(refs.get(t.id))
            assertEquals(ImageSource.DEVICE, ref.source)
            assertEquals("image/jpeg", ref.mimeType)
            assertTrue(images.fileFor(t.id).length() > 0)
        }
        // The resolved pictures reach the UI state.
        vm.await("resolved") { it.images.keys == tokens.map { t -> t.id }.toSet() }

        withContext(Dispatchers.Main) { vm.addImages(listOf(uri)) }
        val refused = vm.await("refused") { it.error != null }
        assertEquals(EditorError.ImageLimitReached, refused.error)
        assertEquals(ImageLimit.PER_ENTRY, refused.imageCount)
        assertEquals(ImageLimit.PER_ENTRY, refs.allIds().size)

        // Discard: the draft goes and every picture with it.
        withContext(Dispatchers.Main) { vm.onDiscardDraft() }
        vm.await("closed") { it.closed }
        assertTrue(refs.allIds().isEmpty())
        assertTrue(imagesDir.listFiles().orEmpty().isEmpty())
    }

    @Test fun notAnImageIsRefusedAndNothingIsLeft() = runBlocking<Unit> {
        val vm = editor()
        vm.await("loaded") { !it.isLoading }
        withContext(Dispatchers.Main) { vm.addImages(listOf(TestImageProvider.uri(TestImageProvider.FAKE).toString())) }
        val s = vm.await("refused") { it.error != null && it.addingInline == 0 }
        assertEquals(EditorError.ImageUnsupported, s.error)
        assertEquals(0, s.imageCount)
        assertFalse(s.hasDraft)
        assertTrue(refs.allIds().isEmpty())
        withContext(Dispatchers.Main) { vm.onDiscardDraft() }
        vm.await("closed") { it.closed }
    }

    private companion object {
        const val TIMEOUT_MS = 30_000L
        const val POLL_MS = 50L
    }
}
