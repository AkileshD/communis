package io.github.akileshd.communis.feature.archive

import androidx.lifecycle.SavedStateHandle
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import io.github.akileshd.communis.feature.archive.ui.MemoryViewModel
import io.github.akileshd.communis.testing.FakeAudioStore
import io.github.akileshd.communis.testing.FakeDrawingStore
import io.github.akileshd.communis.testing.FakeEntryRepository
import io.github.akileshd.communis.testing.FakeImageStore
import io.github.akileshd.communis.testing.T0
import io.github.akileshd.communis.testing.entryOn
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MemoryViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val entries = FakeEntryRepository()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.vm(handle: SavedStateHandle = SavedStateHandle()): Pair<MemoryViewModel, EntryDeletion> {
        val deletion = EntryDeletion(entries, FakeImageStore(), FakeAudioStore(), FakeDrawingStore(), { it }, backgroundScope)
        val vm = MemoryViewModel(handle, entries, FakeImageStore(), deletion, Random(3), Clock.fixed(T0, ZoneOffset.UTC), ZoneOffset.UTC)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return vm to deletion
    }

    @Test fun showsOneAndThenAnother() = runTest(dispatcher) {
        repeat(3) { entries.put(entryOn("e$it", LocalDate.of(2024, 1, 1 + it))) }
        entries.put(entryOn("new", LocalDate.of(2026, 12, 8)))
        val (vm, _) = vm()
        val first = vm.uiState.value.memory?.entry?.id
        assertTrue(first in setOf("e0", "e1", "e2"))
        assertTrue(vm.uiState.value.canShuffle)
        vm.another()
        advanceUntilIdle()
        assertNotEquals(first, vm.uiState.value.memory?.entry?.id)
    }

    @Test fun deletingTheShownOneMovesOn() = runTest(dispatcher) {
        repeat(2) { entries.put(entryOn("e$it", LocalDate.of(2024, 1, 1 + it))) }
        val (vm, deletion) = vm()
        val first = requireNotNull(vm.uiState.value.memory).entry.id
        deletion.request(first, null)
        runCurrent()
        assertNotEquals(first, vm.uiState.value.memory?.entry?.id)
        assertFalse(vm.uiState.value.canShuffle)
    }

    @Test fun nothingOldEnoughIsAnEmptyScreen() = runTest(dispatcher) {
        entries.put(entryOn("new", LocalDate.of(2026, 12, 1)))
        val (vm, _) = vm()
        assertNull(vm.uiState.value.memory)
        assertFalse(vm.uiState.value.loading)
    }
}
