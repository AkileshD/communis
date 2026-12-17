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
/** Writing a letter to later (DECISIONS.md #160). Today is 9 Dec 2026 in this zone. */
class EditorLetterTest {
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

    private fun TestScope.vm(vararg args: Pair<String, Any?>) = EditorViewModel(
        SavedStateHandle(mapOf(*args)),
        entries, drafts, folders, SaveEntry(entries, refs, images, audioStore, drawingStore), images, refs, shares, audioRepo, audioStore, drawingStore, camera, drawings, diaries,
        { "editor-${ids++}" }, clock, zone, appScope,
    ).also { advanceUntilIdle() }

    private val today = LocalDate.of(2026, 12, 9)

    @Test fun aNewLetterOpensInAYearAndTheDateIsKeptOnTheDraft() = runTest(dispatcher) {
        val vm = vm(EditorViewModel.ARG_LETTER to true)
        assertEquals(today.plusYears(1), vm.uiState.value.letterDate)
        vm.onBodyChange(TextFieldValue("Dear me", TextRange(7)))
        vm.onOpensOnChange(LocalDate.of(2030, 1, 1))
        advanceUntilIdle()
        val draft = drafts.drafts.value.values.single()
        assertEquals(LocalDate.of(2030, 1, 1), draft.opensOn)
        // Resumed from Keep writing, without the route's flag.
        assertEquals(LocalDate.of(2030, 1, 1), vm(EditorViewModel.ARG_DRAFT_ID to draft.id).uiState.value.letterDate)
    }

    @Test fun onlyLaterDaysAreAccepted() = runTest(dispatcher) {
        val vm = vm(EditorViewModel.ARG_LETTER to true)
        val before = vm.uiState.value.letterDate
        vm.onOpensOnChange(today)
        vm.onOpensOnChange(today.minusDays(3))
        assertEquals(before, vm.uiState.value.letterDate)
        vm.onOpensOnChange(today.plusDays(1))
        assertEquals(today.plusDays(1), vm.uiState.value.letterDate)
    }

    @Test fun savingALetterGoesBackInsteadOfShowingIt() = runTest(dispatcher) {
        val vm = vm(EditorViewModel.ARG_LETTER to true)
        vm.onTitleChange("Dear me")
        vm.onSaveClick()
        vm.onCoverChosen(CoverChoice.Default)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.savedLetter)
        assertEquals(today.plusYears(1), entries.entries.value.values.single().opensOn)
    }

    @Test fun ordinaryEntriesAreNoLettersAndAnArrivedOneIsEditedLikeAnyEntry() = runTest(dispatcher) {
        val plain = vm()
        assertNull(plain.uiState.value.letterDate)
        plain.onOpensOnChange(today.plusDays(5))
        assertNull(plain.uiState.value.opensOn)
        val e = entries.create(EntryContent("Old", "b", today, opensOn = today))
        val vm = vm(EditorViewModel.ARG_ENTRY_ID to e.id)
        assertNull(vm.uiState.value.letterDate)
        vm.onTitleChange("Old letter")
        vm.onSaveClick()
        vm.onCoverChosen(CoverChoice.Default)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.savedLetter)
        assertEquals("still remembers it was a letter", today, entries.getEntry(e.id)?.opensOn)
    }
}
