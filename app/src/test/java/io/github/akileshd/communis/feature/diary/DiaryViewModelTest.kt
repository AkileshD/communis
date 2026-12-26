package io.github.akileshd.communis.feature.diary

import androidx.lifecycle.SavedStateHandle
import io.github.akileshd.communis.R
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.details.Experience
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import io.github.akileshd.communis.feature.diary.domain.DiaryMark
import io.github.akileshd.communis.feature.diary.ui.DiaryTab
import io.github.akileshd.communis.feature.diary.ui.DiaryUiState
import io.github.akileshd.communis.feature.diary.ui.DiaryViewModel
import io.github.akileshd.communis.testing.FakeAudioStore
import io.github.akileshd.communis.testing.FakeDiaryRepository
import io.github.akileshd.communis.testing.FakeDrawingStore
import io.github.akileshd.communis.testing.FakeEntryRepository
import io.github.akileshd.communis.testing.FakeImageStore
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** The Diary screen's state (#233, #234) over fakes. */
@OptIn(ExperimentalCoroutinesApi::class)
class DiaryViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val entries = FakeEntryRepository()
    private val diaries = FakeDiaryRepository(entries)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.vm(handle: SavedStateHandle = SavedStateHandle()): DiaryViewModel {
        val deletion = EntryDeletion(entries, FakeImageStore(), FakeAudioStore(), FakeDrawingStore(), { it }, backgroundScope)
        return DiaryViewModel(handle, diaries, FakeImageStore(), deletion).also { vm ->
            backgroundScope.launch { vm.uiState.collect {} }
            backgroundScope.launch { vm.manage.collect {} }
            advanceUntilIdle()
        }
    }

    private fun DiaryViewModel.ready() = uiState.value as DiaryUiState.Ready

    @Test fun theFirstTabOpensAndShowsItsMonths() = runTest(dispatcher) {
        entries.create(EntryContent("Frieren", "b", LocalDate.of(2026, 11, 3), details = EntryDetails(diaryId = "diary-ANIME_MANGA", experience = Experience.AGAIN)))
        entries.create(EntryContent("Dandadan", "b", LocalDate.of(2026, 12, 1), details = EntryDetails(diaryId = "diary-ANIME_MANGA")))
        entries.create(EntryContent("Aftersun", "b", LocalDate.of(2026, 12, 2), details = EntryDetails(diaryId = "diary-MOVIES")))
        val vm = vm()
        val s = vm.ready()
        assertEquals("diary-ANIME_MANGA", s.selected.id)
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11)), s.months.map { it.month })
        assertEquals(listOf(DiaryMark.Again), s.months[1].rows.single().marks)
        vm.select("diary-MOVIES")
        advanceUntilIdle()
        assertEquals(listOf("Aftersun"), vm.ready().months.flatMap { it.rows }.map { it.title })
    }

    @Test fun theRouteOrTheSavedTabWinsAndAHiddenOneFallsBack() = runTest(dispatcher) {
        val handle = SavedStateHandle(mapOf(DiaryViewModel.ARG_DIARY_ID to "diary-TV"))
        val vm = vm(handle)
        assertEquals("diary-TV", vm.ready().selected.id)
        diaries.setHidden("diary-TV", true)
        advanceUntilIdle()
        assertEquals("diary-ANIME_MANGA", vm.ready().selected.id)
        assertEquals("three diaries and Others", 4, vm.ready().tabs.size)
        listOf("diary-ANIME_MANGA", "diary-MOVIES", "diary-BOOKS").forEach { diaries.setHidden(it, true) }
        advanceUntilIdle()
        assertEquals("every diary hidden", listOf(DiaryTab.Others), vm.ready().tabs)
        assertEquals(DiaryTab.Others, vm.ready().selected)
    }

    @Test fun entriesWithoutADiaryAreInOthersTheLastTab() = runTest(dispatcher) {
        entries.create(EntryContent("A walk", "b", LocalDate.of(2026, 12, 20)))
        entries.create(EntryContent("Aftersun", "b", LocalDate.of(2026, 12, 2), details = EntryDetails(diaryId = "diary-MOVIES")))
        entries.create(EntryContent("Dune", "b", LocalDate.of(2026, 12, 3), details = EntryDetails(diaryId = "diary-BOOKS")))
        diaries.setHidden("diary-BOOKS", true)
        val handle = SavedStateHandle()
        val vm = vm(handle)
        assertEquals(DiaryTab.Others, vm.ready().tabs.last())
        fun titles() = vm.ready().months.flatMap { it.rows }.map { it.title }
        vm.select(DiaryTab.Others.id)
        advanceUntilIdle()
        assertEquals("a hidden diary keeps its entries", listOf("A walk"), titles())
        assertEquals("the tab is remembered", DiaryTab.Others, vm(handle).ready().selected)

        val walk = entries.entries.value.values.first { it.title == "A walk" }.id
        diaries.setDiary(walk, "diary-MOVIES")
        advanceUntilIdle()
        assertEquals(emptyList<String>(), titles())
        assertEquals("Others isn't a diary to manage", 4, vm.manage.value.size)
    }

    @Test fun naming() = runTest(dispatcher) {
        val vm = vm()
        assertEquals(R.string.diary_name_duplicate, vm.create("movies"))
        assertEquals("the app's own tab", R.string.diary_name_duplicate, vm.create(" others "))
        assertNull(vm.create("Games"))
        advanceUntilIdle()
        assertEquals(5, vm.manage.value.size)
        val games = vm.manage.value.first { it.diary.name == "Games" }.diary.id
        assertEquals(R.string.diary_built_in, vm.rename("diary-TV", "Telly"))
        assertNull(vm.rename(games, "Video games"))
        vm.delete(games)
        advanceUntilIdle()
        assertEquals(4, vm.manage.value.size)
    }
}
