package io.github.akileshd.communis.feature.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.details.Experience
import io.github.akileshd.communis.domain.details.FavouriteMoment
import io.github.akileshd.communis.domain.details.FixedStamp
import io.github.akileshd.communis.domain.details.Stamp
import io.github.akileshd.communis.domain.model.NewEntryRelations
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
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
/** The Details row in the editor (#166–#177): marks autosave to the draft; links and Comfort pile per #175. */
class EditorDetailsTest {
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

    private fun TestScope.draft() = drafts.drafts.value.values.single()

    @Test fun marksAutosaveToTheDraftEvenBeforeAWord() = runTest(dispatcher) {
        val vm = vm()
        vm.onToggleStamp(Stamp.Fixed(FixedStamp.STAYED))
        vm.onExperienceChange(Experience.AGAIN)
        vm.onUnfinishedChange(true)
        vm.onMomentTimeChange("1:12:40")
        vm.onMomentNoteChange("the bell")
        vm.onOwnWordChange("cozy")
        vm.onAddOwnWord()
        advanceTimeBy(EditorViewModel.AUTOSAVE_DELAY_MS + 1)
        advanceUntilIdle()
        val expected = EntryDetails(listOf(Stamp.Fixed(FixedStamp.STAYED), Stamp.Custom("cozy")), Experience.AGAIN, true, FavouriteMoment(4360, "the bell"))
        assertEquals(expected, draft().details)
        assertEquals("", vm.uiState.value.details.ownWord)
        // Marks alone don't make it saveable (#176 a).
        assertFalse(vm.uiState.value.canSave)
    }

    @Test fun theDiaryAutosavesLeadsTheSummaryAndSaves() = runTest(dispatcher) {
        val vm = vm()
        val movies = "diary-MOVIES"
        assertEquals(listOf("Anime & Manga", "Movies", "TV", "Books"), vm.uiState.value.details.diaryChoices.map { it.name })
        vm.onDiaryChange(movies)
        advanceTimeBy(EditorViewModel.AUTOSAVE_DELAY_MS + 1)
        advanceUntilIdle()
        assertEquals("a diary alone keeps the draft", movies, draft().details.diaryId)
        assertFalse(vm.uiState.value.canSave)
        assertEquals(io.github.akileshd.communis.domain.details.DetailsSummary.Part.Diary("Movies"), vm.uiState.value.details.summary.first())
        vm.onTitleChange("Perfect Days")
        vm.onBodyChange(body("Toilets of Tokyo."))
        vm.onSaveClick()
        vm.onCoverChosen(io.github.akileshd.communis.feature.editor.domain.CoverChoice.Default)
        advanceUntilIdle()
        assertEquals(movies, entries.entries.value.values.single().details.diaryId)
    }

    @Test fun aHiddenDiaryIsOfferedOnlyToItsOwnEntries() = runTest(dispatcher) {
        diaries.setHidden("diary-BOOKS", true)
        val e = entries.create(EntryContent("Dune", "b", LocalDate.of(2026, 1, 1), details = EntryDetails(diaryId = "diary-BOOKS")))
        assertEquals(3, vm().uiState.value.details.diaryChoices.size)
        val own = vm(entryId = e.id).uiState.value.details
        assertEquals(listOf(false, false, false, true), own.diaryChoices.map { it.hidden })
        assertEquals("Books", own.diaryName)
        own.withDiary(null).let { assertNull(it.details.diaryId) }
    }

    @Test fun aSixthStampIsRefusedAndNothingChanges() = runTest(dispatcher) {
        val vm = vm()
        FixedStamp.entries.take(5).forEach { vm.onToggleStamp(Stamp.Fixed(it)) }
        vm.onToggleStamp(Stamp.Fixed(FixedStamp.STAYED))
        assertTrue(vm.uiState.value.details.stampsFull)
        assertEquals(5, vm.uiState.value.details.details.stamps.size)
        // Taking one off clears the line.
        vm.onToggleStamp(Stamp.Fixed(FixedStamp.MOVED))
        assertFalse(vm.uiState.value.details.stampsFull)
    }

    @Test fun anInvalidTimeKeepsTheLastValidMoment() = runTest(dispatcher) {
        val vm = vm()
        vm.onMomentTimeChange("12:40")
        vm.onMomentTimeChange("12:4x")
        assertTrue(vm.uiState.value.details.momentInvalid)
        assertEquals(FavouriteMoment(760), vm.uiState.value.details.details.moment)
        vm.onMomentTimeChange("")
        assertNull(vm.uiState.value.details.details.moment)
    }

    @Test fun suggestionsAreEarlierOwnWordsNotOnThisEntry() = runTest(dispatcher) {
        entries.create(EntryContent("Old", "b", LocalDate.of(2026, 1, 1), details = EntryDetails(listOf(Stamp.Custom("cozy"), Stamp.Custom("rain")))))
        val vm = vm()
        advanceUntilIdle()
        assertEquals(listOf("cozy", "rain"), vm.uiState.value.details.suggestions)
        vm.onAddSuggestion("rain")
        assertEquals(listOf("cozy"), vm.uiState.value.details.suggestions)
    }

    @Test fun aNewEntrysLinkWaitsOnTheDraftAndIsMadeOnSave() = runTest(dispatcher) {
        val ep9 = entries.create(EntryContent("Frieren, episode 9", "b", LocalDate.of(2026, 1, 9)))
        val vm = vm()
        vm.onTitleChange("Frieren, episode 10")
        vm.onOpenLinkSheet()
        advanceUntilIdle()
        assertEquals(listOf(ep9.id), vm.uiState.value.details.linkSheet?.rows?.map { it.id })
        vm.onLinkTo(ep9.id)
        vm.onComfortPileChange(true)
        advanceUntilIdle()
        assertNull(vm.uiState.value.details.linkSheet)
        assertEquals(ep9.id, vm.uiState.value.details.linked?.id)
        assertEquals(2, vm.uiState.value.details.linked?.threadSize)
        assertEquals(NewEntryRelations(ep9.id, true), draft().relations)
        // Nothing is linked yet.
        assertNull(entries.entries.value.getValue(ep9.id).threadId)
        vm.onCoverChosen(CoverChoice.Default)
        advanceUntilIdle()
        val saved = vm.uiState.value.savedEntryId
        assertNotNull(saved)
        val thread = entries.entries.value.getValue(ep9.id).threadId
        assertNotNull(thread)
        assertEquals(thread, entries.entries.value.getValue(saved!!).threadId)
        assertTrue(saved in folders.members.value.getValue(folders.comfort.id))
    }

    @Test fun aLinkToAnEntryDeletedMeanwhileIsDropped() = runTest(dispatcher) {
        val target = entries.create(EntryContent("Gone soon", "b", LocalDate.of(2026, 1, 9)))
        val vm = vm()
        vm.onBodyChange(body("New one."))
        vm.onLinkTo(target.id)
        advanceUntilIdle()
        entries.delete(target.id)
        advanceUntilIdle()
        assertNull(vm.uiState.value.details.linked)
        assertNull(vm.uiState.value.details.relations.linkToEntryId)
        vm.onCoverChosen(CoverChoice.Default)
        advanceUntilIdle()
        val saved = vm.uiState.value.savedEntryId
        assertNotNull(saved)
        assertNull(entries.entries.value.getValue(saved!!).threadId)
    }

    @Test fun discardDropsMarksAndThePendingLink() = runTest(dispatcher) {
        val target = entries.create(EntryContent("Target", "b", LocalDate.of(2026, 1, 9)))
        val vm = vm()
        vm.onToggleStamp(Stamp.Fixed(FixedStamp.CRIED))
        vm.onLinkTo(target.id)
        advanceUntilIdle()
        assertTrue(drafts.drafts.value.isNotEmpty())
        vm.onDiscardDraft()
        advanceUntilIdle()
        assertTrue(drafts.drafts.value.isEmpty())
        assertNull(entries.entries.value.getValue(target.id).threadId)
        assertEquals(1, entries.entries.value.size)
    }

    @Test fun aSavedEntrysLinkAndComfortPileActAtOnce() = runTest(dispatcher) {
        val a = entries.create(EntryContent("A", "a", LocalDate.of(2026, 1, 1)))
        val b = entries.create(EntryContent("B", "b", LocalDate.of(2026, 1, 2)))
        val c = entries.create(EntryContent("C", "c", LocalDate.of(2026, 1, 3)))
        entries.link(a.id, c.id)
        val vm = vm(entryId = b.id)
        advanceUntilIdle()
        vm.onOpenLinkSheet()
        advanceUntilIdle()
        assertEquals(listOf(c.id, a.id), vm.uiState.value.details.linkSheet?.rows?.map { it.id })
        vm.onLinkTo(c.id)
        vm.onComfortPileChange(true)
        advanceUntilIdle()
        // B joins A and C's thread, shown next to the one before it.
        assertEquals(a.id, vm.uiState.value.details.linked?.id)
        assertEquals(3, vm.uiState.value.details.linked?.threadSize)
        assertTrue(b.id in folders.members.value.getValue(folders.comfort.id))
        // The link sheet now offers neither B nor its thread.
        vm.onOpenLinkSheet()
        advanceUntilIdle()
        assertEquals(emptyList<String>(), vm.uiState.value.details.linkSheet?.rows?.map { it.id })
        // Discard leaves them (#175).
        vm.onDiscardDraft()
        advanceUntilIdle()
        assertNotNull(entries.entries.value.getValue(b.id).threadId)
        vm.onUnlink()
        advanceUntilIdle()
    }

    @Test fun unlinkTakesASavedEntryOut() = runTest(dispatcher) {
        val a = entries.create(EntryContent("A", "a", LocalDate.of(2026, 1, 1)))
        val b = entries.create(EntryContent("B", "b", LocalDate.of(2026, 1, 2)))
        entries.link(a.id, b.id)
        val vm = vm(entryId = b.id)
        advanceUntilIdle()
        assertEquals(a.id, vm.uiState.value.details.linked?.id)
        vm.onUnlink()
        advanceUntilIdle()
        assertNull(vm.uiState.value.details.linked)
        assertNull(entries.entries.value.getValue(a.id).threadId)
    }

    @Test fun marksOfASavedEntryAreSavedWithIt() = runTest(dispatcher) {
        val e = entries.create(EntryContent("Perfect Days", "Trees.", LocalDate.of(2026, 1, 1)))
        val vm = vm(entryId = e.id)
        advanceUntilIdle()
        vm.onExperienceChange(Experience.FIRST)
        vm.onCoverChosen(CoverChoice.Default)
        advanceUntilIdle()
        assertEquals(Experience.FIRST, entries.entries.value.getValue(e.id).details.experience)
    }

    @Test fun reopeningADraftRestoresTheRowCollapsed() = runTest(dispatcher) {
        val first = vm()
        first.onToggleDetails()
        first.onMomentTimeChange("72:40")
        first.onMomentNoteChange("rain")
        advanceTimeBy(EditorViewModel.AUTOSAVE_DELAY_MS + 1)
        advanceUntilIdle()
        val again = vm(draftId = draft().id)
        advanceUntilIdle()
        val d = again.uiState.value.details
        assertFalse(d.expanded)
        assertEquals("1:12:40", d.momentText)
        assertEquals("rain", d.momentNote)
    }

    /**
     * On the device, Main.immediate runs load() inside the constructor until its first real
     * suspension; with fakes that never suspend, an eager dispatcher does the same. Every field
     * load() touches must already be initialised (a crash found on the emulator, Round 4).
     */
    @Test fun opensWhenLoadRunsInsideTheConstructor() = runTest(dispatcher) {
        val target = entries.create(EntryContent("Frieren, episode 9", "b", LocalDate.of(2026, 1, 9)))
        drafts.save(null, io.github.akileshd.communis.domain.model.DraftContent(null, "Ep 10", "", LocalDate.of(2026, 1, 10), relations = NewEntryRelations(target.id)))
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val vm = vm(draftId = draft().id)
        assertEquals(target.id, vm.uiState.value.details.linked?.id)
    }

    @Test fun aSavedEntryInAThreadCanLinkAgainAndTheThreadsMerge() = runTest(dispatcher) {
        val a = entries.create(EntryContent("A", "a", LocalDate.of(2026, 1, 1)))
        val b = entries.create(EntryContent("B", "b", LocalDate.of(2026, 1, 2)))
        val c = entries.create(EntryContent("C", "c", LocalDate.of(2026, 1, 3)))
        val d = entries.create(EntryContent("D", "d", LocalDate.of(2026, 1, 4)))
        entries.link(a.id, b.id)
        entries.link(c.id, d.id)
        val vm = vm(entryId = a.id)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.details.canLink)
        vm.onOpenLinkSheet()
        advanceUntilIdle()
        // Its own thread (A, B) is left out; the other thread is offered.
        assertEquals(listOf(d.id, c.id), vm.uiState.value.details.linkSheet?.rows?.map { it.id })
        vm.onLinkTo(c.id)
        advanceUntilIdle()
        assertEquals(4, vm.uiState.value.details.linked?.threadSize)
        assertEquals(1, listOf(a, b, c, d).map { entries.entries.value.getValue(it.id).threadId }.toSet().size)
    }

    @Test fun aNewEntryShowsTheLinkOrTheLinkedEntryNotBoth() = runTest(dispatcher) {
        val t = entries.create(EntryContent("T", "t", LocalDate.of(2026, 1, 1)))
        val vm = vm()
        assertTrue(vm.uiState.value.details.canLink)
        vm.onLinkTo(t.id)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.details.canLink)
    }
}
