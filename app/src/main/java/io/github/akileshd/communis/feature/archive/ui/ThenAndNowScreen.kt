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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.EmptyNote
import io.github.akileshd.communis.core.designsystem.component.EntryCardUi
import io.github.akileshd.communis.core.designsystem.component.coverFrame
import io.github.akileshd.communis.core.designsystem.component.openEntry
import io.github.akileshd.communis.core.designsystem.component.previewCards
import io.github.akileshd.communis.core.designsystem.component.rememberDateFormatter
import io.github.akileshd.communis.core.designsystem.cover.CoverTitle
import io.github.akileshd.communis.core.designsystem.cover.EntryCover
import io.github.akileshd.communis.core.designsystem.motion.CoverSection
import io.github.akileshd.communis.core.designsystem.motion.coverKey
import io.github.akileshd.communis.core.designsystem.motion.sharedCover
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.cardFor
import io.github.akileshd.communis.domain.model.Entry
import io.github.akileshd.communis.domain.model.EntrySort
import io.github.akileshd.communis.domain.model.ThenAndNow
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.repository.FolderRepository
import io.github.akileshd.communis.domain.text.EntryText
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@Immutable
data class SideUi(val entry: EntryCardUi, val excerpt: String)

/** [folderName] null: the two share their title. */
@Immutable
data class PairUi(val then: SideUi, val now: SideUi, val folderName: String?)

@Immutable
data class ThenAndNowUiState(val loading: Boolean = true, val pairs: List<PairUi> = emptyList())

/** Archive → Then and now (DECISIONS.md #159). */
@HiltViewModel
class ThenAndNowViewModel @Inject constructor(
    entries: EntryRepository,
    folders: FolderRepository,
    images: ImageStore,
    deletion: EntryDeletion,
) : ViewModel() {
    val uiState: StateFlow<ThenAndNowUiState> = combine(
        entries.observeEntries(EntrySort.EXPERIENCED_ON),
        folders.observeFolders(),
        folders.observeMembers(),
        deletion.hidden,
    ) { all, list, members, hidden ->
        fun side(e: Entry) = SideUi(images.cardFor(e), EntryText.excerpt(e.title, e.bodyPlain, EXCERPT_CHARS))
        ThenAndNowUiState(
            loading = false,
            pairs = ThenAndNow.pairs(all.filterNot { it.id in hidden }, list, members).map { PairUi(side(it.then), side(it.now), it.folder?.name) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ThenAndNowUiState())

    private companion object {
        const val EXCERPT_CHARS = 240
        const val STOP_MS = 5_000L
    }
}

@Composable
fun ThenAndNowRoute(onBack: () -> Unit, onOpenEntry: (String) -> Unit, viewModel: ThenAndNowViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ThenAndNowScreen(state, onBack, onOpenEntry)
}

@Composable
fun ThenAndNowScreen(state: ThenAndNowUiState, onBack: () -> Unit, onOpenEntry: (String) -> Unit, modifier: Modifier = Modifier) {
    val spacing = CommunisTheme.spacing
    val stacked = LocalDensity.current.fontScale >= CommunisTheme.sizes.chipWrapFontScale
    Column(modifier.fillMaxSize().statusBarsPadding()) {
        BackRow(onBack)
        LazyColumn(
            contentPadding = PaddingValues(start = spacing.gutter, end = spacing.gutter, bottom = spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(spacing.xl),
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        ) {
            item(key = "title") {
                Text(
                    stringResource(R.string.then_and_now),
                    style = CommunisTheme.typography.displaySmall,
                    color = CommunisTheme.palette.ink,
                    modifier = Modifier.padding(top = spacing.sm).semantics { heading() },
                )
            }
            if (!state.loading && state.pairs.isEmpty()) {
                item(key = "empty") { EmptyNote(stringResource(R.string.then_and_now_empty), padding = PaddingValues()) }
            }
            items(state.pairs, key = { it.then.entry.id + it.now.entry.id }) { pair -> PairBlock(pair, stacked, onOpenEntry) }
        }
    }
}

@Composable
private fun PairBlock(pair: PairUi, stacked: Boolean, onOpenEntry: (String) -> Unit) {
    val spacing = CommunisTheme.spacing
    val showTitles = pair.folderName != null
    Column {
        Text(
            pair.folderName?.let { stringResource(R.string.then_and_now_folder, it) } ?: pair.now.entry.title.orEmpty(),
            style = CommunisTheme.typography.titleMedium,
            color = CommunisTheme.palette.ink,
            modifier = Modifier.padding(bottom = spacing.sm).semantics { heading() },
        )
        if (stacked) {
            Side(stringResource(R.string.then_label), pair.then, showTitles, onOpenEntry, Modifier.fillMaxWidth(STACKED_WIDTH))
            Side(stringResource(R.string.now_label), pair.now, showTitles, onOpenEntry, Modifier.fillMaxWidth(STACKED_WIDTH).padding(top = spacing.lg))
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                Side(stringResource(R.string.then_label), pair.then, showTitles, onOpenEntry, Modifier.weight(1f))
                Side(stringResource(R.string.now_label), pair.now, showTitles, onOpenEntry, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Side(label: String, side: SideUi, showTitle: Boolean, onOpenEntry: (String) -> Unit, modifier: Modifier) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    val title = side.entry.title ?: stringResource(R.string.entry_untitled)
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .openEntry(side.entry.id, CoverSection.THEN_NOW, title, interaction) { onOpenEntry(side.entry.id) }
            .semantics(mergeDescendants = true) {},
    ) {
        Text(label.uppercase(), style = CommunisTheme.type.sectionLabel, color = palette.muted, modifier = Modifier.padding(bottom = spacing.xs))
        EntryCover(
            cover = side.entry.cover,
            titleSize = CoverTitle.Medium,
            modifier = Modifier
                .sharedCover(coverKey(CoverSection.THEN_NOW, side.entry.id))
                .fillMaxWidth()
                .aspectRatio(CommunisTheme.sizes.defaultCoverAspect)
                .coverFrame(CommunisTheme.shapeTokens.coverLarge),
        )
        if (showTitle) {
            Text(title, style = CommunisTheme.type.cardTitle, color = palette.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = spacing.xs))
        }
        Text(rememberDateFormatter().format(side.entry.experiencedOn), style = CommunisTheme.type.meta, color = palette.faint, modifier = Modifier.padding(top = spacing.xxs))
        if (side.excerpt.isNotEmpty()) {
            Text(
                side.excerpt,
                style = CommunisTheme.typography.bodyMedium,
                color = palette.reading,
                maxLines = EXCERPT_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = spacing.xs),
            )
        }
    }
}

private const val EXCERPT_LINES = 5
private const val STACKED_WIDTH = 0.62f

private fun previewPairs() = previewCards().let { c ->
    ThenAndNowUiState(
        loading = false,
        pairs = listOf(
            PairUi(SideUi(c[1], "The first time I only saw the toilets."), SideUi(c[1].copy(id = "x"), "Now it is all about the light between the trees."), null),
            PairUi(SideUi(c[3], "Ice, mostly."), SideUi(c[0], "The fight is staged like a held breath."), "Winter"),
        ),
    )
}

@Preview(showBackground = true, heightDp = 760)
@Composable
private fun ThenAndNowPreview() {
    CommunisTheme(darkTheme = false) { Surface(color = CommunisTheme.palette.background) { ThenAndNowScreen(previewPairs(), {}, {}) } }
}

@Preview(showBackground = true, heightDp = 760, fontScale = 2f, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ThenAndNowLargeDarkPreview() {
    CommunisTheme(darkTheme = true) { Surface(color = CommunisTheme.palette.background) { ThenAndNowScreen(previewPairs(), {}, {}) } }
}
