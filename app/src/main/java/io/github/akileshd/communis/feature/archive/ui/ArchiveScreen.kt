package io.github.akileshd.communis.feature.archive.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
import io.github.akileshd.communis.core.designsystem.component.EntryThumbnail
import io.github.akileshd.communis.core.designsystem.component.PinnedChip
import io.github.akileshd.communis.core.designsystem.component.SectionRow
import io.github.akileshd.communis.core.designsystem.component.previewCards
import io.github.akileshd.communis.core.designsystem.component.rememberDateFormatter
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.motion.CoverSection
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.cardFor
import io.github.akileshd.communis.core.common.IoDispatcher
import io.github.akileshd.communis.domain.model.EntrySort
import io.github.akileshd.communis.domain.model.FolderSummary
import io.github.akileshd.communis.domain.model.Memories
import io.github.akileshd.communis.domain.model.OnThisDay
import io.github.akileshd.communis.domain.model.ThenAndNow
import io.github.akileshd.communis.domain.model.WaitingLetters
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.repository.FolderRepository
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import io.github.akileshd.communis.feature.folders.ui.FolderNameDialog
import io.github.akileshd.communis.feature.folders.ui.FolderNameError
import io.github.akileshd.communis.feature.folders.ui.toError
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

@Immutable
data class OnThisDayUi(val entry: EntryCardUi, val ago: OnThisDay.Ago)

@Immutable
data class LetterUi(val entry: EntryCardUi, val writtenOn: LocalDate)

@Immutable
/** [builtIn]: the Comfort pile (#171), drawn with its own icon. */
data class FolderRowUi(val id: String, val name: String, val count: Int, val builtIn: Boolean = false)

/** The screens behind Archive → Looking back, in row order. */
enum class LookingBack { YearInCovers, Memory, ThenAndNow }

sealed interface ArchiveUiState {
    data object Loading : ArchiveUiState
    data object Error : ArchiveUiState

    @Immutable
    data class Ready(
        val pinned: List<EntryCardUi>,
        val folders: List<FolderRowUi>,
        val onThisDay: List<OnThisDayUi>,
        /** Looking back rows that have something to show (#156). */
        val lookingBack: Set<LookingBack> = emptySet(),
        /** Letters whose date has come (#160): the very top. */
        val arrived: List<LetterUi> = emptyList(),
        val waiting: WaitingLetters = WaitingLetters.NONE,
    ) : ArchiveUiState
}

/** Archive tab (DECISIONS.md #59, #67): Pinned, Folders, On this day. */
@HiltViewModel
class ArchiveViewModel @Inject constructor(
    entries: EntryRepository,
    private val folders: FolderRepository,
    images: ImageStore,
    deletion: EntryDeletion,
    clock: Clock,
    zone: ZoneId,
    @IoDispatcher io: CoroutineDispatcher,
) : ViewModel() {
    private val letters = combine(entries.observeArrivedLetters(), entries.observeWaitingLetters(), deletion.hidden) { arrived, waiting, hidden ->
        arrived.filterNot { it.id in hidden }.map { LetterUi(images.cardFor(it), it.createdAt.atZone(zone).toLocalDate()) } to waiting
    }

    val uiState: StateFlow<ArchiveUiState> = combine(
        entries.observePinned(),
        folders.observeFolderSummaries(),
        entries.observeEntries(EntrySort.EXPERIENCED_ON),
        folders.observeMembers(),
        deletion.hidden,
    ) { pinned, summaries, all, members, hidden ->
        val today = clock.instant().atZone(zone).toLocalDate()
        val visible = all.filterNot { it.id in hidden }
        ArchiveUiState.Ready(
            pinned = pinned.filterNot { it.id in hidden }.map(images::cardFor),
            folders = summaries.map(FolderSummary::toRow),
            onThisDay = OnThisDay.select(visible, today)
                .map { OnThisDayUi(images.cardFor(it), OnThisDay.ago(it.experiencedOn, today)) },
            lookingBack = buildSet {
                if (visible.isNotEmpty()) add(LookingBack.YearInCovers)
                if (Memories.pool(visible, today).isNotEmpty()) add(LookingBack.Memory)
                if (ThenAndNow.pairs(visible, summaries.map { it.folder }, members).isNotEmpty()) add(LookingBack.ThenAndNow)
            },
        )
    }
        .combine(letters) { ready, (arrived, waiting) -> ready.copy(arrived = arrived, waiting = waiting) as ArchiveUiState }
        // On this day, Memories and Then and now walk the whole journal: not on the main thread (Phase 6, A5).
        .flowOn(io)
        .catch { emit(ArchiveUiState.Error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ArchiveUiState.Loading)

    suspend fun createFolder(name: String): FolderNameError? = folders.create(name).toError()

    private companion object {
        const val STOP_MS = 5_000L
    }
}

private fun FolderSummary.toRow() = FolderRowUi(folder.id, folder.name, entryCount, builtIn = folder.builtIn != null)

@Composable
fun ArchiveRoute(
    onOpenEntry: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    onLookBack: (LookingBack) -> Unit,
    onWriteLetter: () -> Unit,
    onOpenDiary: () -> Unit,
    viewModel: ArchiveViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var naming by rememberSaveable { mutableStateOf(false) }
    ArchiveScreen(state, onOpenEntry, onOpenFolder, onNewFolder = { naming = true }, onLookBack = onLookBack, onWriteLetter = onWriteLetter, onOpenDiary = onOpenDiary)
    if (naming) {
        FolderNameDialog(
            title = stringResource(R.string.folder_name_title_new),
            confirmLabel = stringResource(R.string.folder_name_create),
            initial = "",
            onSubmit = viewModel::createFolder,
            onDismiss = { naming = false },
        )
    }
}

@Composable
fun ArchiveScreen(
    state: ArchiveUiState,
    onOpenEntry: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    onNewFolder: () -> Unit,
    modifier: Modifier = Modifier,
    onLookBack: (LookingBack) -> Unit = {},
    onWriteLetter: () -> Unit = {},
    onOpenDiary: () -> Unit = {},
) {
    val spacing = CommunisTheme.spacing
    Column(
        modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Text(
            text = stringResource(R.string.screen_archive),
            style = CommunisTheme.typography.displaySmall,
            color = CommunisTheme.palette.ink,
            modifier = Modifier
                .padding(start = spacing.gutter, end = spacing.gutter, top = spacing.lg)
                .semantics { heading() },
        )
        when (state) {
            ArchiveUiState.Loading -> Unit
            ArchiveUiState.Error -> Note(stringResource(R.string.dbfail_body))
            is ArchiveUiState.Ready -> {
                // The Diary is always here, at the very top (#233, #234).
                Spacer(Modifier.height(spacing.sm))
                LookingBackRow(CommunisIcons.Diary, stringResource(R.string.diary_open), onOpenDiary)
                if (state.arrived.isNotEmpty()) {
                    SectionRow(stringResource(R.string.letter_arrived))
                    state.arrived.forEach { letter ->
                        ThumbnailRow(letter.entry, stringResource(R.string.letter_written_on, rememberDateFormatter().format(letter.writtenOn)), onClick = { onOpenEntry(letter.entry.id) })
                    }
                }
                SectionRow(stringResource(R.string.home_pinned))
                if (state.pinned.isEmpty()) {
                    EmptyNote(stringResource(R.string.archive_pinned_empty))
                } else {
                    // A new pin goes first; show it instead of keeping the old scroll anchor. Only when
                    // it changes: coming back from an entry keeps the row where it was (#179).
                    val pinnedState = rememberLazyListState()
                    val newestPinId = state.pinned.firstOrNull()?.id
                    var shownNewestPinId by rememberSaveable { mutableStateOf(newestPinId) }
                    LaunchedEffect(newestPinId) {
                        if (newestPinId != shownNewestPinId) {
                            pinnedState.scrollToItem(0)
                            shownNewestPinId = newestPinId
                        }
                    }
                    LazyRow(
                        state = pinnedState,
                        contentPadding = PaddingValues(horizontal = spacing.gutter),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    ) {
                        items(state.pinned, key = { it.id }) { entry ->
                            PinnedChip(entry, CoverSection.ARCHIVE, onClick = { onOpenEntry(entry.id) }, large = true)
                        }
                    }
                }

                SectionRow(stringResource(R.string.archive_folders)) { SectionLink(stringResource(R.string.folders_new), onNewFolder) }
                if (state.folders.isEmpty()) {
                    EmptyNote(stringResource(R.string.archive_folders_empty))
                } else {
                    state.folders.forEach { folder -> FolderRow(folder, onClick = { onOpenFolder(folder.id) }) }
                }

                // Only shown when something happened on this day (#104).
                if (state.onThisDay.isNotEmpty()) {
                    SectionRow(stringResource(R.string.archive_on_this_day))
                    state.onThisDay.forEach { item -> OnThisDayRow(item, onClick = { onOpenEntry(item.entry.id) }) }
                }

                if (state.lookingBack.isNotEmpty()) {
                    SectionRow(stringResource(R.string.archive_looking_back))
                    LookingBack.entries.filter { it in state.lookingBack }.forEach { kind ->
                        when (kind) {
                            LookingBack.YearInCovers -> LookingBackRow(CommunisIcons.Grid, stringResource(R.string.year_in_covers)) { onLookBack(kind) }
                            LookingBack.Memory -> LookingBackRow(CommunisIcons.Shuffle, stringResource(R.string.memory_shuffle)) { onLookBack(kind) }
                            LookingBack.ThenAndNow -> LookingBackRow(CommunisIcons.ThenNow, stringResource(R.string.then_and_now)) { onLookBack(kind) }
                        }
                    }
                }

                Letters(state.waiting, onWriteLetter)
            }
        }
        Spacer(Modifier.height(spacing.xl))
    }
}

/** Letters to later (#160): how many wait and when the next one opens, never what is in them. */
@Composable
private fun Letters(waiting: WaitingLetters, onWrite: () -> Unit) {
    SectionRow(stringResource(R.string.letters)) { SectionLink(stringResource(R.string.letter_write), onWrite) }
    val next = waiting.next
    if (waiting.count == 0 || next == null) {
        EmptyNote(stringResource(R.string.letters_empty))
    } else {
        Note(pluralStringResource(R.plurals.letters_waiting, waiting.count, waiting.count, rememberDateFormatter().format(next)))
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = CommunisTheme.typography.bodyMedium,
        color = CommunisTheme.palette.muted,
        modifier = Modifier.padding(horizontal = CommunisTheme.spacing.gutter, vertical = CommunisTheme.spacing.xs),
    )
}

@Composable
private fun SectionLink(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = CommunisTheme.sizes.touchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = CommunisTheme.spacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = CommunisTheme.type.link, color = CommunisTheme.palette.accentText)
    }
}

@Composable
private fun FolderRow(folder: FolderRowUi, onClick: () -> Unit) {
    val palette = CommunisTheme.palette
    val countLabel = pluralStringResource(R.plurals.home_entry_count, folder.count, folder.count)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = CommunisTheme.sizes.folderRowHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = "${folder.name}, $countLabel" }
            .padding(horizontal = CommunisTheme.spacing.gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (folder.builtIn) CommunisIcons.Comfort else CommunisIcons.Folder, contentDescription = null, tint = palette.muted, modifier = Modifier.size(CommunisTheme.sizes.folderIcon))
        Spacer(Modifier.width(CommunisTheme.spacing.md))
        Text(
            folder.name,
            style = CommunisTheme.typography.titleMedium,
            color = palette.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(folder.count.toString(), style = CommunisTheme.type.metaLarge, color = palette.faint)
    }
}

@Composable
private fun OnThisDayRow(item: OnThisDayUi, onClick: () -> Unit) =
    ThumbnailRow(item.entry, stringResource(R.string.meta_separator, agoLabel(item.ago), rememberDateFormatter().format(item.entry.experiencedOn)), onClick)

/** A small cover, the title and one quiet line: On this day, and letters that arrived. */
@Composable
private fun ThumbnailRow(entry: EntryCardUi, meta: String, onClick: () -> Unit) {
    val palette = CommunisTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CommunisTheme.spacing.gutter - CommunisTheme.spacing.thumbGap / 2, vertical = CommunisTheme.spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EntryThumbnail(entry, CoverSection.ARCHIVE, onClick = onClick)
        Spacer(Modifier.width(CommunisTheme.spacing.sm))
        Column(
            Modifier
                .weight(1f)
                .clickable(role = Role.Button, onClick = onClick),
        ) {
            Text(
                entry.title ?: stringResource(R.string.entry_untitled),
                style = CommunisTheme.type.cardTitle,
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                meta,
                style = CommunisTheme.type.meta,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun previewState(): ArchiveUiState.Ready {
    val cards = previewCards()
    return ArchiveUiState.Ready(
        pinned = cards.take(2),
        folders = listOf(FolderRowUi("a", "Anime", 12), FolderRowUi("b", "Films with my sister", 4), FolderRowUi("c", "Rewatch", 0)),
        onThisDay = listOf(
            OnThisDayUi(cards.first(), OnThisDay.Ago.Years(1)),
            OnThisDayUi(cards.last(), OnThisDay.Ago.Months(3)),
        ),
        lookingBack = LookingBack.entries.toSet(),
        arrived = listOf(LetterUi(cards[2], LocalDate.of(2025, 12, 12))),
        waiting = WaitingLetters(1, LocalDate.of(2027, 12, 12)),
    )
}

@Preview(showBackground = true, heightDp = 760)
@Composable
private fun ArchiveScreenPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) { ArchiveScreen(previewState(), {}, {}, {}) }
    }
}

@Preview(showBackground = true, heightDp = 760, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ArchiveScreenDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) { ArchiveScreen(previewState(), {}, {}, {}) }
    }
}

@Preview(showBackground = true)
@Composable
private fun ArchiveScreenEmptyPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) {
            ArchiveScreen(ArchiveUiState.Ready(emptyList(), emptyList(), emptyList()), {}, {}, {})
        }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ArchiveScreenEmptyDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) {
            ArchiveScreen(ArchiveUiState.Ready(emptyList(), emptyList(), emptyList()), {}, {}, {})
        }
    }
}
