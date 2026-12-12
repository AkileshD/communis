package io.github.akileshd.communis.feature.archive.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.EntryCardUi
import io.github.akileshd.communis.core.designsystem.component.SectionLabel
import io.github.akileshd.communis.core.designsystem.component.coverFrame
import io.github.akileshd.communis.core.designsystem.component.openEntry
import io.github.akileshd.communis.core.designsystem.component.previewCards
import io.github.akileshd.communis.core.designsystem.component.rememberDateFormatter
import io.github.akileshd.communis.core.designsystem.component.rememberMonthFormatter
import io.github.akileshd.communis.core.designsystem.cover.CoverTitle
import io.github.akileshd.communis.core.designsystem.cover.EntryCover
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.motion.CoverSection
import io.github.akileshd.communis.core.designsystem.motion.coverKey
import io.github.akileshd.communis.core.designsystem.motion.sharedCover
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.cardFor
import io.github.akileshd.communis.domain.model.EntrySort
import io.github.akileshd.communis.domain.model.YearInCovers
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import java.time.Month
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@Immutable
data class MonthUi(val month: Month, val entries: List<EntryCardUi>)

@Immutable
data class YearUiState(
    val loading: Boolean = true,
    /** Null: nothing written yet (or everything was deleted). */
    val year: Int? = null,
    val months: List<MonthUi> = emptyList(),
    /** The neighbouring years that have entries. */
    val earlier: Int? = null,
    val later: Int? = null,
)

/** Archive → Year in covers (DECISIONS.md #157). The year survives rotation and process death. */
@HiltViewModel
class YearInCoversViewModel @Inject constructor(
    private val handle: SavedStateHandle,
    entries: EntryRepository,
    images: ImageStore,
    deletion: EntryDeletion,
) : ViewModel() {
    val uiState: StateFlow<YearUiState> = combine(
        entries.observeEntries(EntrySort.EXPERIENCED_ON),
        deletion.hidden,
        handle.getStateFlow<Int?>(KEY_YEAR, null),
    ) { all, hidden, wanted ->
        val list = all.filterNot { it.id in hidden }
        val years = YearInCovers.years(list)
        val year = YearInCovers.shown(years, wanted) ?: return@combine YearUiState(loading = false)
        val at = years.indexOf(year)
        YearUiState(
            loading = false,
            year = year,
            months = YearInCovers.months(list, year).map { MonthUi(it.month, it.entries.map(images::cardFor)) },
            earlier = years.getOrNull(at + 1),
            later = years.getOrNull(at - 1),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), YearUiState())

    fun show(year: Int) {
        handle[KEY_YEAR] = year
    }

    private companion object {
        const val KEY_YEAR = "year"
        const val STOP_MS = 5_000L
    }
}

@Composable
fun YearInCoversRoute(onBack: () -> Unit, onOpenEntry: (String) -> Unit, viewModel: YearInCoversViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    YearInCoversScreen(state, onBack, onOpenEntry, viewModel::show)
}

@Composable
fun YearInCoversScreen(state: YearUiState, onBack: () -> Unit, onOpenEntry: (String) -> Unit, onYear: (Int) -> Unit, modifier: Modifier = Modifier) {
    val spacing = CommunisTheme.spacing
    Column(modifier.fillMaxSize().statusBarsPadding()) {
        BackRow(onBack)
        state.year?.let { YearHeader(it, state.earlier, state.later, onYear) }
        if (!state.loading && state.year == null) {
            Text(
                stringResource(R.string.year_empty),
                style = CommunisTheme.typography.bodyMedium,
                color = CommunisTheme.palette.muted,
                modifier = Modifier.padding(horizontal = spacing.gutter, vertical = spacing.sm),
            )
        }
        val months = rememberMonthFormatter()
        val grid = rememberLazyGridState()
        // Another year starts at January, not where the last one was left.
        LaunchedEffect(state.year) { if (grid.firstVisibleItemIndex > 0 && state.year != null) grid.scrollToItem(0) }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(CommunisTheme.sizes.yearCoverMinWidth),
            state = grid,
            contentPadding = PaddingValues(start = spacing.gutter, end = spacing.gutter, bottom = spacing.xxl),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        ) {
            state.months.forEach { month ->
                item(key = month.month.name, span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(top = spacing.md), verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel(months.format(month.month), Modifier.weight(1f).semantics { heading() })
                        Text(month.entries.size.toString(), style = CommunisTheme.type.meta, color = CommunisTheme.palette.faint)
                    }
                }
                items(month.entries, key = { it.id }) { entry -> DayCover(entry, onClick = { onOpenEntry(entry.id) }) }
            }
        }
    }
}

/** The year with ‹ › beside it; an arrow is there only when that way has a year with entries. */
@Composable
private fun YearHeader(year: Int, earlier: Int?, later: Int?, onYear: (Int) -> Unit) {
    val spacing = CommunisTheme.spacing
    Row(Modifier.fillMaxWidth().padding(start = spacing.gutter, end = spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Text(
            year.toString(),
            style = CommunisTheme.typography.displaySmall,
            color = CommunisTheme.palette.ink,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        YearStep(earlier, forward = false, onYear)
        YearStep(later, forward = true, onYear)
    }
}

@Composable
private fun YearStep(year: Int?, forward: Boolean, onYear: (Int) -> Unit) {
    IconButton(onClick = { year?.let(onYear) }, enabled = year != null) {
        Icon(
            CommunisIcons.Back,
            contentDescription = year?.toString() ?: stringResource(if (forward) R.string.year_no_later else R.string.year_no_earlier),
            tint = if (year != null) CommunisTheme.palette.ink else CommunisTheme.palette.chipStroke,
            modifier = Modifier.size(CommunisTheme.sizes.icon).rotate(if (forward) HALF_TURN else 0f),
        )
    }
}

@Composable
private fun DayCover(entry: EntryCardUi, onClick: () -> Unit) {
    val title = entry.title ?: stringResource(R.string.entry_untitled)
    val label = stringResource(R.string.year_cover_a11y, title, rememberDateFormatter().format(entry.experiencedOn))
    val interaction = remember { MutableInteractionSource() }
    Column(
        Modifier
            .openEntry(entry.id, CoverSection.YEAR, title, interaction, onClick)
            .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        EntryCover(
            cover = entry.cover,
            titleSize = CoverTitle.Initial,
            modifier = Modifier
                .sharedCover(coverKey(CoverSection.YEAR, entry.id))
                .fillMaxWidth()
                .aspectRatio(CommunisTheme.sizes.defaultCoverAspect)
                .coverFrame(CommunisTheme.shapeTokens.coverSmall),
        )
        Text(
            entry.experiencedOn.dayOfMonth.toString(),
            style = CommunisTheme.type.meta,
            color = CommunisTheme.palette.faint,
            modifier = Modifier.padding(top = CommunisTheme.spacing.xxs),
        )
    }
}

private const val HALF_TURN = 180f

private fun previewYear() = previewCards().let { c ->
    YearUiState(loading = false, year = 2026, months = listOf(MonthUi(Month.MARCH, c.take(2)), MonthUi(Month.DECEMBER, c.drop(2))), earlier = 2025)
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun YearInCoversPreview() {
    CommunisTheme(darkTheme = false) { Surface(color = CommunisTheme.palette.background) { YearInCoversScreen(previewYear(), {}, {}, {}) } }
}

@Preview(showBackground = true, heightDp = 700, fontScale = 2f, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun YearInCoversLargeDarkPreview() {
    CommunisTheme(darkTheme = true) { Surface(color = CommunisTheme.palette.background) { YearInCoversScreen(previewYear(), {}, {}, {}) } }
}
