package io.github.akileshd.communis.feature.search

import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.SavedStateHandle
import io.github.akileshd.communis.domain.model.Folder
import io.github.akileshd.communis.domain.model.FolderMembershipResult
import io.github.akileshd.communis.domain.model.FolderNameResult
import io.github.akileshd.communis.domain.model.FolderSummary
import io.github.akileshd.communis.domain.model.SearchFilters
import io.github.akileshd.communis.domain.model.SearchQuery
import io.github.akileshd.communis.domain.model.SearchResult
import io.github.akileshd.communis.domain.repository.FolderRepository
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import io.github.akileshd.communis.feature.search.ui.ExcerptText
import io.github.akileshd.communis.feature.search.ui.FilterChipKind
import io.github.akileshd.communis.feature.search.ui.SearchContent
import io.github.akileshd.communis.feature.search.ui.SearchViewModel
import io.github.akileshd.communis.testing.FakeEntryRepository
import io.github.akileshd.communis.testing.FakeAudioStore
import io.github.akileshd.communis.testing.FakeDrawingStore
import io.github.akileshd.communis.testing.FakeImageStore
import io.github.akileshd.communis.testing.T0
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val entries = FakeEntryRepository()
    private val folders = FakeFolders()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.vm(handle: SavedStateHandle = SavedStateHandle()): SearchViewModel {
        val vm = SearchViewModel(handle, entries, folders, FakeImageStore(), EntryDeletion(entries, FakeImageStore(), FakeAudioStore(), FakeDrawingStore(), { it }, backgroundScope))
        backgroundScope.launch { vm.uiState.collect {} }
        return vm
    }

    private fun result(id: String, excerpt: String? = null) = SearchResult(
        id = id, title = null, bodyPrefix = "First line\nSecond line", coverImageId = null, defaultCoverKey = null,
        accentColor = null, experiencedOn = LocalDate.of(2026, 1, 1), pinned = false, excerpt = excerpt,
    )

    private val runs get() = entries.searchQueries.filterIsInstance<SearchQuery.Run>()

    @Test fun blankQueryWithNoFiltersIsIdle() = runTest(dispatcher) {
        entries.searchResults.value = listOf(result("a"))
        val vm = vm()
        advanceUntilIdle()
        assertEquals(SearchContent.Idle, vm.uiState.value.content)
        assertTrue(runs.isEmpty())
    }

    @Test fun typingIsDebounced() = runTest(dispatcher) {
        entries.searchResults.value = listOf(result("a"))
        val vm = vm()
        runCurrent()
        vm.onQueryChange("f")
        advanceTimeBy(100)
        vm.onQueryChange("fr")
        advanceTimeBy(100)
        vm.onQueryChange("fri")
        advanceTimeBy(SearchViewModel.DEBOUNCE_MS - 1)
        runCurrent()
        assertTrue("no search before the pause", runs.isEmpty())
        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf("fri*"), runs.map { it.match })
        assertEquals(listOf("a"), (vm.uiState.value.content as SearchContent.Results).items.map { it.id })
    }

    @Test fun clearingTheQueryIsImmediate() = runTest(dispatcher) {
        val vm = vm()
        vm.onQueryChange("perfect")
        advanceUntilIdle()
        vm.onClearQuery()
        runCurrent()
        assertEquals(SearchContent.Idle, vm.uiState.value.content)
        assertEquals("", vm.uiState.value.query)
    }

    @Test fun filtersApplyWithoutText() = runTest(dispatcher) {
        entries.searchResults.value = listOf(result("p"))
        val vm = vm()
        vm.onPinnedToggle()
        vm.onHasPhotoToggle()
        vm.onFolder("f1")
        advanceUntilIdle()
        assertEquals(SearchQuery.Run(null, null, null, "f1", pinnedOnly = true, hasPhoto = true), runs.last())
        assertEquals("Anime", vm.uiState.value.folderName)
        // Filter-only rows have no snippet: the excerpt skips the line used as the fallback title.
        val row = (vm.uiState.value.content as SearchContent.Results).items.single()
        assertEquals("First line", row.title)
        assertEquals("Second line", row.excerpt)
    }

    @Test fun dateRangeValidated() = runTest(dispatcher) {
        val vm = vm()
        val jan = LocalDate.of(2026, 1, 1)
        val mar = LocalDate.of(2026, 3, 1)
        vm.onDateRange(mar, jan)
        advanceUntilIdle()
        assertEquals(SearchFilters(), vm.uiState.value.filters)
        vm.onDateRange(jan, mar)
        advanceUntilIdle()
        assertEquals(SearchFilters(from = jan, to = mar), vm.uiState.value.filters)
        assertEquals(SearchQuery.Run(null, jan, mar, null, false, false), runs.last())
    }

    @Test fun invalidRangeRestoredFromStateShowsMessage() = runTest(dispatcher) {
        val handle = SavedStateHandle(mapOf(SearchViewModel.KEY_FROM to 20_000L, SearchViewModel.KEY_TO to 19_000L))
        val vm = vm(handle)
        advanceUntilIdle()
        assertEquals(SearchContent.InvalidRange, vm.uiState.value.content)
    }

    @Test fun clearFiltersResetsEveryFilter() = runTest(dispatcher) {
        val vm = vm()
        vm.onPinnedToggle()
        vm.onFolder("f2")
        vm.onDateRange(LocalDate.of(2026, 1, 1), null)
        vm.onClearFilters()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.filters.isEmpty)
        assertEquals(SearchContent.Idle, vm.uiState.value.content)
    }

    @Test fun restoresQueryAndFiltersFromSavedState() = runTest(dispatcher) {
        entries.searchResults.value = listOf(result("r", excerpt = "a \u0002quiet\u0003 day"))
        val handle = SavedStateHandle(
            mapOf(
                SearchViewModel.KEY_QUERY to "Quiet",
                SearchViewModel.KEY_PINNED to true,
                SearchViewModel.KEY_FROM to LocalDate.of(2026, 1, 1).toEpochDay(),
            ),
        )
        val vm = vm(handle)
        runCurrent()
        // Restored text runs at once, without waiting for the debounce.
        assertEquals(SearchQuery.Run("quiet*", LocalDate.of(2026, 1, 1), null, null, true, false), runs.single())
        val state = vm.uiState.value
        assertEquals("Quiet", state.query)
        assertTrue(state.filters.pinnedOnly)
        assertEquals("a \u0002quiet\u0003 day", (state.content as SearchContent.Results).items.single().excerpt)
    }

    /** #117: the chip row is the same whatever order the filters were tapped in. */
    @Test fun chipOrderIgnoresTapOrder() = runTest(dispatcher) {
        val first = vm(SavedStateHandle())
        first.onHasPhotoToggle()
        first.onPinnedToggle()
        first.onFolder("f2")
        val second = vm(SavedStateHandle())
        second.onFolder("f2")
        second.onPinnedToggle()
        second.onHasPhotoToggle()
        advanceUntilIdle()
        val expected = listOf(FilterChipKind.Folder, FilterChipKind.Pinned, FilterChipKind.HasPhoto, FilterChipKind.Clear, FilterChipKind.Date)
        assertEquals(expected, first.uiState.value.chips.map { it.kind })
        assertEquals(expected, second.uiState.value.chips.map { it.kind })
    }

    @Test fun chipRowFollowsFiltersOnAndOff() = runTest(dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.chips.any { it.kind == FilterChipKind.Clear })
        vm.onPinnedToggle()
        advanceUntilIdle()
        assertEquals(listOf(FilterChipKind.Pinned, FilterChipKind.Clear), vm.uiState.value.chips.take(2).map { it.kind })
        vm.onPinnedToggle()
        advanceUntilIdle()
        assertEquals(
            listOf(FilterChipKind.Date, FilterChipKind.Folder, FilterChipKind.Pinned, FilterChipKind.HasPhoto),
            vm.uiState.value.chips.map { it.kind },
        )
    }

    @Test fun queryAndFiltersAreWrittenToSavedStateOnly() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val vm = vm(handle)
        vm.onQueryChange("amelie")
        vm.onHasPhotoToggle()
        assertEquals("amelie", handle.get<String>(SearchViewModel.KEY_QUERY))
        assertEquals(true, handle.get<Boolean>(SearchViewModel.KEY_PHOTO))
    }

    @Test fun loadingOnlyAfterDelay() = runTest(dispatcher) {
        val slow = MutableStateFlow<List<SearchResult>?>(null)
        val vm = SearchViewModel(SavedStateHandle(), object : io.github.akileshd.communis.domain.repository.EntryRepository by entries {
            override fun search(query: SearchQuery): Flow<List<SearchResult>> =
                if (query is SearchQuery.Run) kotlinx.coroutines.flow.flow { slow.collect { if (it != null) emit(it) } } else entries.search(query)
        }, folders, FakeImageStore(), EntryDeletion(entries, FakeImageStore(), FakeAudioStore(), FakeDrawingStore(), { it }, backgroundScope))
        backgroundScope.launch { vm.uiState.collect {} }
        vm.onPinnedToggle()
        advanceTimeBy(SearchViewModel.LOADING_DELAY_MS - 1)
        runCurrent()
        assertFalse(vm.uiState.value.content is SearchContent.Loading)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(SearchContent.Loading, vm.uiState.value.content)
        slow.value = emptyList()
        runCurrent()
        assertEquals(SearchContent.Results(emptyList()), vm.uiState.value.content)
    }

    @Test fun excerptMarkersBecomeStrongerWeight() {
        val style = SpanStyle(fontWeight = FontWeight.SemiBold)
        val text = ExcerptText.annotate("the \u0002quiet\u0003 one", style)
        assertEquals("the quiet one", text.text)
        val span = text.spanStyles.single()
        assertEquals(4 to 9, span.start to span.end)
        assertEquals(style, span.item)
    }

    @Test fun plainExcerptKeepsFirstLineWhenTitled() {
        assertEquals("First line Second line", SearchViewModel.plainExcerpt("Title", "First line\n\nSecond line"))
        assertEquals("Second line", SearchViewModel.plainExcerpt(null, "First line\n\nSecond line"))
    }
}

private class FakeFolders : FolderRepository {
    private val folders = MutableStateFlow(listOf(Folder("f1", "Anime", T0, 0), Folder("f2", "Films", T0, 1)))
    override fun observeFolders(): Flow<List<Folder>> = folders
    override fun observeFolderSummaries(): Flow<List<FolderSummary>> = emptyFlow()
    override fun observeMembers(): Flow<Map<String, Set<String>>> = emptyFlow()
    override fun observeFolder(id: String): Flow<Folder?> = emptyFlow()
    override fun observeFolderIdsForEntry(entryId: String): Flow<Set<String>> = emptyFlow()
    override suspend fun create(name: String): FolderNameResult = error("not used")
    override suspend fun rename(id: String, name: String): FolderNameResult = error("not used")
    override suspend fun delete(id: String): io.github.akileshd.communis.domain.model.DeleteFolderResult = error("not used")
    override suspend fun addEntry(entryId: String, folderId: String): FolderMembershipResult = error("not used")
    override suspend fun removeEntry(entryId: String, folderId: String): Boolean = error("not used")
    override fun observeInComfortPile(entryId: String): Flow<Boolean> = emptyFlow()
    override suspend fun setInComfortPile(entryId: String, inPile: Boolean): FolderMembershipResult = error("not used")
}
