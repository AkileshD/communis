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
import io.github.akileshd.communis.feature.home.domain.MemoryShuffle
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

    private val today = LocalDate.of(2026, 3, 1)
    private val clock = Clock.fixed(today.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC)

    private fun vm(scope: CoroutineScope, random: Random = Random(1)) = HomeViewModel(
        entries, drafts, FakeImageStore(),
        EntryDeletion(entries, FakeImageStore(), FakeAudioStore(), FakeDrawingStore(), { it }, scope),
        MemoryShuffle(random), io.github.akileshd.communis.testing.FakeDiaryRepository(entries), clock, ZoneOffset.UTC, dispatcher,
    )

    private suspend fun ready(vm: HomeViewModel, scope: CoroutineScope, idle: () -> Unit): HomeUiState.Ready {
        scope.launch { vm.uiState.collect {} }
        idle()
        return vm.uiState.value as HomeUiState.Ready
    }

    @Test fun openAMemoryNeedsAnEntryAtLeast30DaysOld() = runTest(dispatcher) {
        entries.create(EntryContent("recent", "b", today.minusDays(29)))
        val vm = vm(backgroundScope)
        assertFalse(ready(vm, backgroundScope) { advanceUntilIdle() }.canOpenMemory)
        assertNull(vm.pickMemory())
        entries.create(EntryContent("old", "b", today.minusDays(30)))
        advanceUntilIdle()
        assertTrue((vm.uiState.value as HomeUiState.Ready).canOpenMemory)
    }

    @Test fun openAMemoryNeverPicksAWaitingLetter() = runTest(dispatcher) {
        // An old "experienced on" date, but it opens next year: never a memory (#160).
        entries.create(EntryContent("letter", "b", today.minusDays(400), opensOn = today.plusDays(10)))
        val vm = vm(backgroundScope)
        assertFalse(ready(vm, backgroundScope) { advanceUntilIdle() }.canOpenMemory)
        assertNull(vm.pickMemory())
        val old = entries.create(EntryContent("old", "b", today.minusDays(90)))
        advanceUntilIdle()
        repeat(5) { assertEquals(old.id, vm.pickMemory()) }
    }

    @Test fun openAMemoryShowsEveryOneBeforeRepeating() = runTest(dispatcher) {
        val ids = (1..6).map { entries.create(EntryContent("m$it", "b", today.minusDays(30L + it))).id }
        entries.create(EntryContent("new", "b", today))
        val vm = vm(backgroundScope)
        ready(vm, backgroundScope) { advanceUntilIdle() }
        val firstRound = List(6) { vm.pickMemory() }
        assertEquals(ids.toSet(), firstRound.toSet())
        val next = vm.pickMemory()
        assertTrue(next in ids)
        assertNotEquals("doesn't start over with the one just opened", firstRound.last(), next)
    }

    @Test fun recentIsLastFiveByExperiencedOnAndDraftShown() = runTest(dispatcher) {
        repeat(12) { i -> entries.create(EntryContent("E$i", "body", LocalDate.of(2026, 1, 1).plusDays(i.toLong()))) }
        entries.create(EntryContent(null, "has image", LocalDate.of(2025, 1, 1), coverImageId = "00000000-0000-4000-8000-000000000001"))
        drafts.save(null, DraftContent(null, null, "**Unfinished** thought", LocalDate.of(2026, 2, 1)))
        val vm = vm(backgroundScope)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val s = vm.uiState.value as HomeUiState.Ready
        assertEquals(5, s.recent.size)
        assertEquals((11 downTo 7).map { "E$it" }, s.recent.map { it.title })
        assertEquals(13, s.count)
        assertTrue(s.recent.first().cover is CoverUi.Default)
        assertTrue(s.pinned.isEmpty())
        assertEquals("Unfinished thought", s.draft?.title)
    }

    @Test fun noDraftMeansNoKeepWriting() = runTest(dispatcher) {
        val vm = vm(backgroundScope)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val s = vm.uiState.value as HomeUiState.Ready
        assertTrue(s.isEmpty)
        assertNull(s.draft)
    }
}
