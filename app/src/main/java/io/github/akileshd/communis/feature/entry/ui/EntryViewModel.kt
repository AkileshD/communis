package io.github.akileshd.communis.feature.entry.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.coverFor
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.text.Markdown
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface EntryUiState {
    data object Loading : EntryUiState
    data object Missing : EntryUiState

    @Immutable
    data class Ready(
        val id: String,
        /** The user's own title; null when the entry has none (the body is shown as is). */
        val title: String?,
        val experiencedOn: LocalDate,
        val cover: CoverUi,
        val blocks: List<Markdown.Block>,
    ) : EntryUiState
}

@HiltViewModel
class EntryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    entries: EntryRepository,
    images: ImageStore,
) : ViewModel() {
    private val entryId: String? = savedStateHandle[ARG_ENTRY_ID]

    val uiState: StateFlow<EntryUiState> = (entryId?.let(entries::observeEntry) ?: flowOf(null))
        .map { entry ->
            entry?.let {
                EntryUiState.Ready(
                    id = it.id,
                    title = it.title,
                    experiencedOn = it.experiencedOn,
                    cover = images.coverFor(it),
                    blocks = Markdown.parse(it.body),
                )
            } ?: EntryUiState.Missing
        }
        .catch { emit(EntryUiState.Missing) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EntryUiState.Loading)

    companion object {
        /** Matches EntryRoute.entryId. */
        const val ARG_ENTRY_ID = "entryId"
    }
}
