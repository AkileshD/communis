package io.github.akileshd.communis.feature.home.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.EmptyNote
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.motion.CoverSection
import io.github.akileshd.communis.core.designsystem.component.EntryCardUi
import io.github.akileshd.communis.core.designsystem.component.GridCard
import io.github.akileshd.communis.core.designsystem.component.previewCards
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.cardFor
import io.github.akileshd.communis.core.common.IoDispatcher
import io.github.akileshd.communis.domain.model.EntrySort
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

@Immutable
data class AllEntriesUiState(val loading: Boolean, val entries: List<EntryCardUi>)

/** "See all" from Home: every entry, "experienced on" newest first. */
@HiltViewModel
class AllEntriesViewModel @Inject constructor(
    entries: EntryRepository,
    images: ImageStore,
    deletion: EntryDeletion,
    @IoDispatcher io: CoroutineDispatcher,
) : ViewModel() {
    val uiState: StateFlow<AllEntriesUiState> = combine(entries.observeEntries(EntrySort.EXPERIENCED_ON), deletion.hidden) { list, hidden ->
        AllEntriesUiState(loading = false, entries = list.filterNot { it.id in hidden }.map(images::cardFor))
    }
        // Every entry becomes a card (word counts included): not on the main thread (Phase 6, A5).
        .flowOn(io)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AllEntriesUiState(true, emptyList()))
}

@Composable
fun AllEntriesRoute(
    onBack: () -> Unit,
    onOpenEntry: (String) -> Unit,
    viewModel: AllEntriesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AllEntriesScreen(state, onBack, onOpenEntry)
}

@Composable
fun AllEntriesScreen(
    state: AllEntriesUiState,
    onBack: () -> Unit,
    onOpenEntry: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = CommunisTheme.spacing
    Column(modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(CommunisTheme.sizes.touchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = CommunisIcons.Back,
                    contentDescription = stringResource(R.string.nav_back),
                    modifier = Modifier.size(CommunisTheme.sizes.icon),
                )
            }
        }
        Text(
            text = stringResource(R.string.all_entries_title),
            style = CommunisTheme.typography.displaySmall,
            color = CommunisTheme.palette.ink,
            modifier = Modifier
                .padding(horizontal = spacing.gutter, vertical = spacing.sm)
                .semantics { heading() },
        )
        if (!state.loading && state.entries.isEmpty()) {
            EmptyNote(stringResource(R.string.home_empty), Modifier.padding(top = spacing.md))
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(CommunisTheme.sizes.gridCardMinWidth),
            contentPadding = PaddingValues(start = spacing.gutter, end = spacing.gutter, top = spacing.md, bottom = spacing.xxl),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.lg),
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        ) {
            items(state.entries, key = { it.id }) { entry ->
                GridCard(entry, CoverSection.GRID, onClick = { onOpenEntry(entry.id) })
            }
        }
    }
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun AllEntriesPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) { AllEntriesScreen(AllEntriesUiState(false, previewCards()), {}, {}) }
    }
}

@Preview(showBackground = true, heightDp = 700, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AllEntriesDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) { AllEntriesScreen(AllEntriesUiState(false, previewCards()), {}, {}) }
    }
}

@Preview(showBackground = true, heightDp = 400)
@Composable
private fun AllEntriesEmptyPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) { AllEntriesScreen(AllEntriesUiState(false, emptyList()), {}, {}) }
    }
}

@Preview(showBackground = true, heightDp = 400, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AllEntriesEmptyDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) { AllEntriesScreen(AllEntriesUiState(false, emptyList()), {}, {}) }
    }
}
