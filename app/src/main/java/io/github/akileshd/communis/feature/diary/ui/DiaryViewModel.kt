package io.github.akileshd.communis.feature.diary.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.coverFor
import io.github.akileshd.communis.domain.model.DiaryResult
import io.github.akileshd.communis.domain.model.DiarySummary
import io.github.akileshd.communis.domain.repository.DiaryRepository
import io.github.akileshd.communis.domain.text.EntryText
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import io.github.akileshd.communis.feature.diary.domain.DiaryLayout
import io.github.akileshd.communis.feature.diary.domain.DiaryMark
import io.github.akileshd.communis.feature.diary.domain.DiaryMonth
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class DiaryTab(val id: String, val name: String) {
    /** Entries without a diary (#245): always the last tab; the screen names it. */
    val isOthers: Boolean get() = id == OTHERS_ID

    companion object {
        /** Not a UUID, so it can't be a diary's id. */
        private const val OTHERS_ID = "others"
        val Others = DiaryTab(OTHERS_ID, "")
    }
}

@Immutable
data class DiaryRowUi(
    val id: String,
    /** Display title (title, else the first line), or null for "Untitled". */
    val title: String?,
    val date: LocalDate,
    val cover: CoverUi,
    val marks: List<DiaryMark>,
)

sealed interface DiaryUiState {
    data object Loading : DiaryUiState
    data object Error : DiaryUiState

    @Immutable
    data class Ready(val tabs: List<DiaryTab>, val selected: DiaryTab, val months: List<DiaryMonth<DiaryRowUi>>) : DiaryUiState
}

/** The Diary (#233, #234): one tab per visible diary and Others last (#245), each with its entries by month, and the manage sheet. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DiaryViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val diaries: DiaryRepository,
    private val images: ImageStore,
    deletion: EntryDeletion,
) : ViewModel() {
    /** The open tab: kept for the process; the route's diary (from an entry) wins the first time. */
    private val selectedId = savedStateHandle.getStateFlow<String?>(KEY_TAB, savedStateHandle.get<String>(ARG_DIARY_ID))

    val uiState: StateFlow<DiaryUiState> = combine(diaries.diaries(), selectedId) { list, id ->
        val tabs = list.filterNot { it.hidden }.map { DiaryTab(it.id, it.name) } + DiaryTab.Others
        tabs to (tabs.firstOrNull { it.id == id } ?: tabs.first())
    }.flatMapLatest { (tabs, tab) ->
        combine(diaries.diaryRows(tab.id.takeUnless { tab.isOthers }), deletion.hidden) { rows, hidden ->
            val months = DiaryLayout.months(rows.filterNot { it.id in hidden }).map { m ->
                DiaryMonth(m.month, m.rows.map { r -> DiaryRowUi(r.id, EntryText.displayTitle(r.title, r.bodyPrefix), r.experiencedOn, images.coverFor(r), DiaryLayout.marks(r)) })
            }
            DiaryUiState.Ready(tabs, tab, months)
        }
    }
        .catch<DiaryUiState> { emit(DiaryUiState.Error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), DiaryUiState.Loading)

    /** Every diary with its count, hidden ones last: the manage sheet. */
    val manage: StateFlow<List<DiarySummary>> = diaries.summaries()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    fun select(id: String) {
        savedStateHandle[KEY_TAB] = id
    }

    suspend fun create(name: String): Int? = diaries.create(name).error()

    suspend fun rename(id: String, name: String): Int? = diaries.rename(id, name).error()

    fun delete(id: String) {
        viewModelScope.launch { diaries.delete(id) }
    }

    fun setHidden(id: String, hidden: Boolean) {
        viewModelScope.launch { diaries.setHidden(id, hidden) }
    }

    fun reorder(ids: List<String>) {
        viewModelScope.launch { diaries.reorder(ids) }
    }

    companion object {
        /** Must match DiaryRoute's property name. */
        const val ARG_DIARY_ID = "diaryId"
        private const val KEY_TAB = "diaryTab"
        private const val STOP_MS = 5_000L
    }
}

/** The message a naming result shows, or null when it worked. */
@StringRes
internal fun DiaryResult.error(): Int? = when (this) {
    is DiaryResult.Success -> null
    DiaryResult.BlankName -> R.string.folder_name_blank
    DiaryResult.TooLong -> R.string.diary_name_too_long
    DiaryResult.DuplicateName -> R.string.diary_name_duplicate
    DiaryResult.Full -> R.string.diary_full
    DiaryResult.BuiltIn -> R.string.diary_built_in
    DiaryResult.NotFound -> R.string.diary_gone
}
