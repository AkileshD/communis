package io.github.akileshd.communis.feature.search.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.database.FtsQuery
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.coverFor
import io.github.akileshd.communis.domain.model.Folder
import io.github.akileshd.communis.domain.model.SearchFilters
import io.github.akileshd.communis.domain.model.SearchQuery
import io.github.akileshd.communis.domain.model.SearchResult
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.repository.FolderRepository
import io.github.akileshd.communis.domain.text.EntryText
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One result row (DESIGN.md → Search). */
@Immutable
data class SearchResultUi(
    val id: String,
    /** Display title (title, else first body line), or null for "Untitled". */
    val title: String?,
    val experiencedOn: LocalDate,
    val pinned: Boolean,
    val cover: CoverUi,
    /** One line of body text; with a text query, matches are wrapped in SearchExcerpt markers. */
    val excerpt: String,
    /** A letter still waiting (#160). */
    val opensOn: LocalDate? = null,
    /** The Unfinished mark (#170), after the date in the meta line. */
    val unfinished: Boolean = false,
)

@Immutable
/** [builtIn]: the Comfort pile (#171), first, with its icon. */
data class FolderOption(val id: String, val name: String, val builtIn: Boolean = false)

sealed interface SearchContent {
    /** Nothing typed, no filter on: a quiet hint, never "every entry". */
    data object Idle : SearchContent

    /** Shown only if results take longer than [SearchViewModel.LOADING_DELAY_MS]. */
    data object Loading : SearchContent

    data object InvalidRange : SearchContent

    data object Error : SearchContent

    /** Empty list = "Nothing matches". */
    @Immutable
    data class Results(val items: List<SearchResultUi>) : SearchContent
}

@Immutable
data class SearchUiState(
    val query: String = "",
    val filters: SearchFilters = SearchFilters(),
    val folders: List<FolderOption> = emptyList(),
    val content: SearchContent = SearchContent.Idle,
) {
    /** The chip row in display order: active filters first (#117). */
    val chips: List<FilterChipSlot> get() = FilterChipOrder.of(filters)

    /** Name of the folder filter, for its chip; null when none (or it was deleted). */
    val folderName: String? get() = filters.folderId?.let { id -> folders.firstOrNull { it.id == id }?.name }
}

/**
 * Search (DECISIONS.md #107). Query and filters live only in [SavedStateHandle] (rotation and
 * process death), never on disk: no search history. Typing is debounced by [DEBOUNCE_MS].
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val handle: SavedStateHandle,
    private val entries: EntryRepository,
    folders: FolderRepository,
    private val images: ImageStore,
    deletion: EntryDeletion,
) : ViewModel() {
    private val queryText: StateFlow<String> = handle.getStateFlow(KEY_QUERY, "")

    private val filters: Flow<SearchFilters> = combine(
        handle.getStateFlow<Long?>(KEY_FROM, null),
        handle.getStateFlow<Long?>(KEY_TO, null),
        handle.getStateFlow<String?>(KEY_FOLDER, null),
        handle.getStateFlow(KEY_PINNED, false),
        handle.getStateFlow(KEY_PHOTO, false),
    ) { from, to, folder, pinned, photo ->
        SearchFilters(from?.let(LocalDate::ofEpochDay), to?.let(LocalDate::ofEpochDay), folder, pinned, photo)
    }

    /** Restored text applies at once; typing waits [DEBOUNCE_MS]; clearing applies at once. */
    private val settledText: Flow<String> = queryText
        .drop(1)
        .debounce { if (it.isBlank()) 0L else DEBOUNCE_MS }
        .onStart { emit(queryText.value) }
        .distinctUntilChanged()

    private val content: Flow<SearchContent> = combine(settledText, filters) { text, f ->
        SearchQuery.of(text, f, FtsQuery::build)
    }
        .distinctUntilChanged()
        .flatMapLatest { query -> contentFor(query) }
        .let { flow -> combine(flow, deletion.hidden) { c, hidden -> c.without(hidden) } }
        .catch { emit(SearchContent.Error) }

    val uiState: StateFlow<SearchUiState> = combine(
        queryText,
        filters,
        folders.observeFolders().map { list -> list.map(Folder::toOption) }.catch { emit(emptyList()) },
        content,
    ) { q, f, options, c -> SearchUiState(q, f, options, c) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            SearchUiState(query = queryText.value, content = SearchContent.Idle),
        )

    private fun contentFor(query: SearchQuery): Flow<SearchContent> = when (query) {
        SearchQuery.Idle -> flowOf(SearchContent.Idle)
        SearchQuery.InvalidRange -> flowOf(SearchContent.InvalidRange)
        SearchQuery.NoTerms -> flowOf(SearchContent.Results(emptyList()))
        is SearchQuery.Run -> channelFlow {
            // Keep the previous content on screen; only say "loading" if it is actually slow.
            val loading = launch {
                delay(LOADING_DELAY_MS)
                send(SearchContent.Loading)
            }
            entries.search(query).collect { results ->
                loading.cancel()
                send(SearchContent.Results(results.map { it.toUi() }))
            }
        }
    }

    private fun SearchResult.toUi(): SearchResultUi {
        val display = EntryText.displayTitle(title, bodyPrefix)
        return SearchResultUi(
            id = id,
            title = display,
            experiencedOn = experiencedOn,
            pinned = pinned,
            cover = images.coverFor(this),
            excerpt = excerpt ?: plainExcerpt(title, bodyPrefix),
            opensOn = opensOn,
            unfinished = unfinished,
        )
    }

    fun onQueryChange(text: String) {
        handle[KEY_QUERY] = text.take(MAX_QUERY_CHARS)
    }

    fun onClearQuery() {
        handle[KEY_QUERY] = ""
    }

    /** From the date range picker. A range that ends before it starts is refused. */
    fun onDateRange(from: LocalDate?, to: LocalDate?) {
        if (from != null && to != null && from.isAfter(to)) return
        handle[KEY_FROM] = from?.toEpochDay()
        handle[KEY_TO] = to?.toEpochDay()
    }

    fun onFolder(folderId: String?) {
        handle[KEY_FOLDER] = folderId
    }

    fun onPinnedToggle() {
        handle[KEY_PINNED] = !(handle.get<Boolean>(KEY_PINNED) ?: false)
    }

    fun onHasPhotoToggle() {
        handle[KEY_PHOTO] = !(handle.get<Boolean>(KEY_PHOTO) ?: false)
    }

    fun onClearFilters() {
        handle[KEY_FROM] = null
        handle[KEY_TO] = null
        handle[KEY_FOLDER] = null
        handle[KEY_PINNED] = false
        handle[KEY_PHOTO] = false
    }

    private fun SearchContent.without(hidden: Set<String>): SearchContent =
        if (this is SearchContent.Results && hidden.isNotEmpty()) SearchContent.Results(items.filterNot { it.id in hidden }) else this

    companion object {
        const val DEBOUNCE_MS = 200L
        const val LOADING_DELAY_MS = 300L
        private const val STOP_TIMEOUT_MS = 5_000L
        private const val MAX_QUERY_CHARS = 500

        const val KEY_QUERY = "search_query"
        const val KEY_FROM = "search_from"
        const val KEY_TO = "search_to"
        const val KEY_FOLDER = "search_folder"
        const val KEY_PINNED = "search_pinned"
        const val KEY_PHOTO = "search_photo"

        /**
         * One-shot flag set on the Search back stack entry's own SavedStateHandle (not the
         * ViewModel's) when the tab is opened from the bottom bar, so the field takes focus.
         */
        const val KEY_FOCUS = "search_focus"

        /**
         * Filter-only rows have no FTS snippet: show the start of the body, skipping the line the
         * title fallback already shows when there is no title.
         */
        fun plainExcerpt(title: String?, bodyPrefix: String): String {
            val lines = bodyPrefix.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            val rest = if (title.isNullOrBlank()) lines.drop(1) else lines
            return rest.joinToString(" ")
        }
    }
}

private fun Folder.toOption() = FolderOption(id, name, builtIn = builtIn != null)
