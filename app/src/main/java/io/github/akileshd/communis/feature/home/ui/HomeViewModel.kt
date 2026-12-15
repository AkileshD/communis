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
import io.github.akileshd.communis.domain.model.Memories
import io.github.akileshd.communis.feature.home.domain.MemoryShuffle
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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
        /** Open a memory (#182) is shown: some entry is at least 30 days old. */
        val canOpenMemory: Boolean = false,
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
    private val memories: MemoryShuffle,
    clock: Clock,
    zone: ZoneId,
) : ViewModel() {
    private val today: LocalDate = clock.instant().atZone(zone).toLocalDate()

    /** Ids Open a memory picks from, as of the last emission. */
    @Volatile private var memoryPool: List<String> = emptyList()

    val uiState: StateFlow<HomeUiState> = combine(
        entries.observeEntries(EntrySort.EXPERIENCED_ON),
        entries.observePinned(),
        drafts.observeLatest(),
        deletion.hidden,
    ) { all, pinned, draft, hidden ->
        val visible = all.filterNot { it.id in hidden }
        val cards = visible.map(images::cardFor)
        memoryPool = Memories.pool(visible, today).map { it.id }
        HomeUiState.Ready(
            recent = cards.take(HomeUiState.RECENT_LIMIT),
            pinned = pinned.filterNot { it.id in hidden }.map(images::cardFor),
            all = cards,
            draft = draft?.toUi(),
            canOpenMemory = memoryPool.isNotEmpty(),
        ) as HomeUiState
    }
        .catch { emit(HomeUiState.Error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState.Loading)

    /** Open a memory (#182): the next random memory's id, or null if there is none. */
    fun pickMemory(): String? = memories.pick(memoryPool)

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

internal fun Draft.toUi() = DraftUi(id, entryId, EntryText.displayTitle(title, PlainText.fromMarkdown(body)), updatedAt)
