package io.github.akileshd.communis.feature.folders.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.EmptyNote
import io.github.akileshd.communis.core.designsystem.component.CommunisMenu
import io.github.akileshd.communis.core.designsystem.component.CommunisMenuItem
import io.github.akileshd.communis.core.designsystem.component.EntryCardUi
import io.github.akileshd.communis.core.designsystem.component.GridCard
import io.github.akileshd.communis.core.designsystem.component.LocalFolderContext
import io.github.akileshd.communis.core.designsystem.component.previewCards
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.motion.CoverSection
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.cardFor
import io.github.akileshd.communis.domain.model.EntrySort
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.repository.FolderRepository
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface FolderUiState {
    data object Loading : FolderUiState

    /** Deleted (here or elsewhere) or never existed. */
    data object Missing : FolderUiState

    data object Error : FolderUiState

    @Immutable
    /** [builtIn]: the Comfort pile (#171): no Rename or Delete. */
    data class Ready(val id: String, val name: String, val entries: List<EntryCardUi>, val builtIn: Boolean = false) : FolderUiState
}

/** One folder: its entries, rename, delete (entries stay). */
@HiltViewModel
class FolderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    entries: EntryRepository,
    private val folders: FolderRepository,
    images: ImageStore,
    deletion: EntryDeletion,
) : ViewModel() {
    private val folderId: String = savedStateHandle.get<String>(ARG_FOLDER_ID).orEmpty()

    val uiState: StateFlow<FolderUiState> = combine(
        folders.observeFolder(folderId),
        entries.observeEntriesInFolder(folderId, EntrySort.EXPERIENCED_ON),
        deletion.hidden,
    ) { folder, list, hidden ->
        if (folder == null) {
            FolderUiState.Missing
        } else {
            FolderUiState.Ready(folder.id, folder.name, list.filterNot { it.id in hidden }.map(images::cardFor), builtIn = folder.builtIn != null)
        }
    }
        .catch { emit(FolderUiState.Error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), FolderUiState.Loading)

    suspend fun rename(name: String): FolderNameError? = folders.rename(folderId, name).toError()

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            folders.delete(folderId)
            onDone()
        }
    }

    companion object {
        /** Must match FolderRoute's property name. */
        const val ARG_FOLDER_ID = "folderId"
        private const val STOP_MS = 5_000L
    }
}

@Composable
fun FolderRoute(
    onBack: () -> Unit,
    onOpenEntry: (String) -> Unit,
    viewModel: FolderViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    FolderScreen(
        state = state,
        onBack = onBack,
        onOpenEntry = onOpenEntry,
        onRename = { renaming = true },
        onDelete = { confirmingDelete = true },
    )
    val ready = state as? FolderUiState.Ready
    if (renaming && ready != null) {
        FolderNameDialog(
            title = stringResource(R.string.folder_name_title_rename),
            confirmLabel = stringResource(R.string.folder_name_save),
            initial = ready.name,
            onSubmit = viewModel::rename,
            onDismiss = { renaming = false },
        )
    }
    if (confirmingDelete && ready != null) {
        DeleteFolderDialog(
            name = ready.name,
            onConfirm = {
                confirmingDelete = false
                viewModel.delete(onDone = onBack)
            },
            onDismiss = { confirmingDelete = false },
        )
    }
}

@Composable
fun FolderScreen(
    state: FolderUiState,
    onBack: () -> Unit,
    onOpenEntry: (String) -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    Column(modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(CommunisTheme.sizes.touchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(CommunisIcons.Back, stringResource(R.string.nav_back), Modifier.size(CommunisTheme.sizes.icon))
            }
            Spacer(Modifier.weight(1f))
            if (state is FolderUiState.Ready && !state.builtIn) {
                var menuOpen by rememberSaveable { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(CommunisIcons.More, stringResource(R.string.entry_more), Modifier.size(CommunisTheme.sizes.icon))
                    }
                    CommunisMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                        CommunisMenuItem(CommunisIcons.Pencil, stringResource(R.string.folder_rename), onClick = {
                            menuOpen = false
                            onRename()
                        })
                        CommunisMenuItem(CommunisIcons.Trash, stringResource(R.string.folder_delete), destructive = true, onClick = {
                            menuOpen = false
                            onDelete()
                        })
                    }
                }
            }
        }
        when (state) {
            FolderUiState.Loading -> Unit
            FolderUiState.Missing -> Note(stringResource(R.string.folder_missing))
            FolderUiState.Error -> Note(stringResource(R.string.dbfail_body))
            is FolderUiState.Ready -> {
                Text(
                    text = state.name,
                    style = CommunisTheme.typography.displaySmall,
                    color = palette.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(horizontal = spacing.gutter, vertical = spacing.sm)
                        .semantics { heading() },
                )
                if (state.entries.isEmpty()) {
                    EmptyNote(stringResource(R.string.folder_empty))
                } else {
                    // Long press inside a folder also offers "Remove from <folder>".
                    CompositionLocalProvider(LocalFolderContext provides state.id) {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(CommunisTheme.sizes.gridCardMinWidth),
                            contentPadding = PaddingValues(start = spacing.gutter, end = spacing.gutter, top = spacing.md, bottom = spacing.xxl),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.lg),
                            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                        ) {
                            items(state.entries, key = { it.id }) { entry ->
                                GridCard(entry, CoverSection.FOLDER, onClick = { onOpenEntry(entry.id) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = CommunisTheme.typography.bodyMedium,
        color = CommunisTheme.palette.muted,
        modifier = Modifier.padding(horizontal = CommunisTheme.spacing.gutter, vertical = CommunisTheme.spacing.sm),
    )
}

@Composable
private fun DeleteFolderDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val palette = CommunisTheme.palette
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.raised,
        titleContentColor = palette.ink,
        textContentColor = palette.muted,
        shape = CommunisTheme.shapes.large,
        title = { Text(stringResource(R.string.folder_delete_title, name), style = CommunisTheme.typography.titleLarge) },
        text = { Text(stringResource(R.string.folder_delete_body), style = CommunisTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.folder_delete_confirm), style = CommunisTheme.typography.labelLarge, color = palette.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.folder_name_cancel), style = CommunisTheme.typography.labelLarge, color = palette.muted)
            }
        },
    )
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun FolderScreenPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) {
            FolderScreen(FolderUiState.Ready("f", "Anime", previewCards()), {}, {}, {}, {})
        }
    }
}

@Preview(showBackground = true, heightDp = 700, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun FolderScreenDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) {
            FolderScreen(FolderUiState.Ready("f", "Anime", emptyList()), {}, {}, {}, {})
        }
    }
}
