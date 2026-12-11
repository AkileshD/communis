package io.github.akileshd.communis.feature.home.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.designsystem.component.EntryCardUi
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.cardFor
import io.github.akileshd.communis.domain.model.Draft
import io.github.akileshd.communis.domain.model.EntrySort
import io.github.akileshd.communis.domain.repository.DraftRepository
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.text.EntryText
import io.github.akileshd.communis.domain.text.PlainText
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Draft shown in the "Keep writing" pop-up. */
@Immutable
data class DraftUi(val id: String, val entryId: String?, val title: String?, val updatedAt: Instant)

sealed interface HomeUiState {
    data object Loading : HomeUiState

    @Immutable
    data class Ready(
        /** Last [RECENT_LIMIT] entries by "experienced on" (DECISIONS.md #58, #62, #118). */
        val recent: List<EntryCardUi>,
        val pinned: List<EntryCardUi>,
        /** Every entry, same order. */
        val all: List<EntryCardUi>,
        val draft: DraftUi?,
    ) : HomeUiState {
        val isEmpty: Boolean get() = all.isEmpty()
    }

    data object Error : HomeUiState

    companion object {
        const val RECENT_LIMIT = 5
    }
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    entries: EntryRepository,
    drafts: DraftRepository,
    images: ImageStore,
    deletion: EntryDeletion,
) : ViewModel() {
    val uiState: StateFlow<HomeUiState> = combine(
        entries.observeEntries(EntrySort.EXPERIENCED_ON),
        entries.observePinned(),
        drafts.observeLatest(),
        deletion.hidden,
    ) { all, pinned, draft, hidden ->
        val cards = all.filterNot { it.id in hidden }.map(images::cardFor)
        HomeUiState.Ready(
            recent = cards.take(HomeUiState.RECENT_LIMIT),
            pinned = pinned.filterNot { it.id in hidden }.map(images::cardFor),
            all = cards,
            draft = draft?.toUi(),
        ) as HomeUiState
    }
        .catch { emit(HomeUiState.Error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState.Loading)

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

internal fun Draft.toUi() = DraftUi(id, entryId, EntryText.displayTitle(title, PlainText.fromMarkdown(body)), updatedAt)
