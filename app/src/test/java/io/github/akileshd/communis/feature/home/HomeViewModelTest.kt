package io.github.akileshd.communis.feature.home

import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.domain.model.DraftContent
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.feature.home.ui.HomeUiState
import io.github.akileshd.communis.feature.home.ui.HomeViewModel
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import io.github.akileshd.communis.testing.FakeDraftRepository
import io.github.akileshd.communis.testing.FakeEntryRepository
import io.github.akileshd.communis.testing.FakeAudioStore
import io.github.akileshd.communis.testing.FakeDrawingStore
import io.github.akileshd.communis.testing.FakeImageStore
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val entries = FakeEntryRepository()
    private val drafts = FakeDraftRepository()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun recentIsLastFiveByExperiencedOnAndDraftShown() = runTest(dispatcher) {
        repeat(12) { i -> entries.create(EntryContent("E$i", "body", LocalDate.of(2026, 1, 1).plusDays(i.toLong()))) }
        entries.create(EntryContent(null, "has image", LocalDate.of(2025, 1, 1), coverImageId = "00000000-0000-4000-8000-000000000001"))
        drafts.save(null, DraftContent(null, null, "**Unfinished** thought", LocalDate.of(2026, 2, 1)))
        val vm = HomeViewModel(entries, drafts, FakeImageStore(), EntryDeletion(entries, FakeImageStore(), FakeAudioStore(), FakeDrawingStore(), { it }, backgroundScope))
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val s = vm.uiState.value as HomeUiState.Ready
        assertEquals(5, s.recent.size)
        assertEquals((11 downTo 7).map { "E$it" }, s.recent.map { it.title })
        assertEquals(13, s.all.size)
        assertTrue(s.all.last().cover is CoverUi.Image)
        assertTrue(s.recent.first().cover is CoverUi.Default)
        assertTrue(s.pinned.isEmpty())
        assertEquals("Unfinished thought", s.draft?.title)
    }

    @Test fun noDraftMeansNoKeepWriting() = runTest(dispatcher) {
        val vm = HomeViewModel(entries, drafts, FakeImageStore(), EntryDeletion(entries, FakeImageStore(), FakeAudioStore(), FakeDrawingStore(), { it }, backgroundScope))
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val s = vm.uiState.value as HomeUiState.Ready
        assertTrue(s.isEmpty)
        assertNull(s.draft)
    }
}
