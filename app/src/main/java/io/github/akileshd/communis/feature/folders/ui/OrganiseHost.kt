package io.github.akileshd.communis.feature.folders.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.CommunisSheet
import io.github.akileshd.communis.core.designsystem.component.EntryActions
import io.github.akileshd.communis.core.designsystem.component.SheetTitle
import io.github.akileshd.communis.core.designsystem.component.LocalEntryActions
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.domain.usecase.EntryDeletion

/**
 * Provides [LocalEntryActions] to [content] and renders the long-press sheet, the folder picker and
 * the delete/undo snackbar for the whole app.
 */
@Composable
fun OrganiseHost(
    viewModel: OrganiseViewModel,
    snackbars: SnackbarHostState,
    content: @Composable () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actions = remember(viewModel) {
        object : EntryActions {
            override fun openMenu(entryId: String, folderId: String?) = viewModel.openMenu(entryId, folderId)
            override fun addToFolder(entryId: String) = viewModel.openFolders(entryId)
            override fun delete(entryId: String, title: String?) = viewModel.delete(entryId, title)
        }
    }
    CompositionLocalProvider(LocalEntryActions provides actions) { content() }

    when (state.sheet) {
        OrganiseSheet.None -> Unit
        OrganiseSheet.Actions -> ActionsSheet(
            state = state,
            onDismiss = viewModel::close,
            onTogglePin = viewModel::togglePin,
            onAddToFolder = viewModel::showFolders,
            onRemoveFromFolder = viewModel::removeFromContextFolder,
            onDelete = viewModel::delete,
            onDiary = viewModel::showDiaries,
        )
        OrganiseSheet.Diaries -> CommunisSheet(viewModel::close) { DiariesContent(state, viewModel::setDiary) }
        OrganiseSheet.Folders -> FoldersSheet(
            state = state,
            onDismiss = viewModel::close,
            onToggle = viewModel::toggleFolder,
            onCreate = viewModel::createFolderWithEntry,
        )
    }

    UndoSnackbars(viewModel, snackbars)
}

@Composable
private fun UndoSnackbars(viewModel: OrganiseViewModel, snackbars: SnackbarHostState) {
    val request by viewModel.lastDeletion.collectAsStateWithLifecycle()
    val failure by viewModel.deletionFailure.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    LaunchedEffect(request) {
        val r = request ?: return@LaunchedEffect
        val message = r.title?.let { resources.getString(R.string.deleted_message, it) } ?: resources.getString(R.string.deleted_untitled)
        val undo = resources.getString(R.string.undo)
        snackbars.currentSnackbarData?.dismiss()
        // Indefinite: EntryDeletion's window is the only clock. When it commits, lastRequest goes
        // null, this effect is cancelled and the snackbar leaves with it, so Undo is never shown
        // for a delete that already happened.
        // withDismissAction: the close (X) button; it means "no undo", so the delete happens now.
        when (snackbars.showSnackbar(message, actionLabel = undo, withDismissAction = true, duration = SnackbarDuration.Indefinite)) {
            SnackbarResult.ActionPerformed -> viewModel.undoDelete(r.entryId)
            SnackbarResult.Dismissed -> viewModel.deleteNow(r.entryId)
        }
    }
    val failedText = stringResource(R.string.delete_failed)
    LaunchedEffect(failure) {
        if (failure is EntryDeletion.Failure.NotDeleted) {
            snackbars.showSnackbar(failedText, duration = SnackbarDuration.Short)
        }
        if (failure != null) viewModel.clearFailure()
    }
}

/** Snackbar in the visual system: Ink pill, Night text, accent action, no shadow. */
@Composable
fun CommunisSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    val palette = CommunisTheme.palette
    val closeLabel = stringResource(R.string.undo_close)
    SnackbarHost(state, modifier) { data ->
        val visuals = data.visuals
        Snackbar(
            shape = CommunisTheme.shapeTokens.keepWriting,
            containerColor = palette.inverseSurface,
            contentColor = palette.onInverseSurface,
            modifier = Modifier.padding(horizontal = CommunisTheme.spacing.gutter, vertical = CommunisTheme.spacing.xs),
            action = visuals.actionLabel?.let { label ->
                {
                    TextButton(onClick = data::performAction) {
                        Text(label, style = CommunisTheme.typography.labelLarge, color = palette.inverseAccentText)
                    }
                }
            },
            dismissAction = if (visuals.withDismissAction) {
                {
                    IconButton(onClick = data::dismiss) {
                        Icon(
                            CommunisIcons.Close,
                            contentDescription = closeLabel,
                            tint = palette.onInverseSurface,
                            modifier = Modifier.size(CommunisTheme.sizes.icon),
                        )
                    }
                }
            } else {
                null
            },
        ) {
            Text(visuals.message)
        }
    }
}

@Composable
private fun ActionsSheet(
    state: OrganiseUiState,
    onDismiss: () -> Unit,
    onTogglePin: () -> Unit,
    onAddToFolder: () -> Unit,
    onRemoveFromFolder: () -> Unit,
    onDelete: () -> Unit,
    onDiary: () -> Unit,
) {
    CommunisSheet(onDismiss) { ActionsContent(state, onTogglePin, onAddToFolder, onRemoveFromFolder, onDelete, onDiary) }
}

@Composable
private fun ActionsContent(
    state: OrganiseUiState,
    onTogglePin: () -> Unit,
    onAddToFolder: () -> Unit,
    onRemoveFromFolder: () -> Unit,
    onDelete: () -> Unit,
    onDiary: () -> Unit = {},
) {
    val palette = CommunisTheme.palette
    SheetTitle(state.title ?: stringResource(R.string.entry_untitled))
    SheetRow(
        icon = CommunisIcons.Pin,
        label = stringResource(if (state.pinned) R.string.action_unpin else R.string.action_pin),
        iconTint = if (state.pinned) palette.accentText else palette.muted,
        onClick = onTogglePin,
    )
    SheetRow(CommunisIcons.Folder, stringResource(R.string.action_add_to_folder), onClick = onAddToFolder)
    if (state.contextFolderId != null && state.contextFolderName != null) {
        SheetRow(CommunisIcons.Close, stringResource(R.string.action_remove_from_folder, state.contextFolderName), onClick = onRemoveFromFolder)
    }
    SheetRow(CommunisIcons.Diary, stringResource(if (state.diaryId == null) R.string.diary_add_to else R.string.diary_change), onClick = onDiary)
    HorizontalDivider(
        thickness = CommunisTheme.sizes.hairline,
        color = palette.hairline,
        modifier = Modifier.padding(vertical = CommunisTheme.spacing.xs),
    )
    SheetRow(CommunisIcons.Trash, stringResource(R.string.action_delete), iconTint = palette.error, textColor = palette.error, onClick = onDelete)
}

@Composable
private fun FoldersSheet(
    state: OrganiseUiState,
    onDismiss: () -> Unit,
    onToggle: (String) -> Unit,
    onCreate: suspend (String) -> FolderNameError?,
) {
    var naming by rememberSaveable { mutableStateOf(false) }
    CommunisSheet(onDismiss) {
        FoldersContent(state, onToggle, onNew = { naming = true }, onDone = onDismiss)
    }
    if (naming) {
        FolderNameDialog(
            title = stringResource(R.string.folder_name_title_new),
            confirmLabel = stringResource(R.string.folder_name_create),
            initial = "",
            onSubmit = onCreate,
            onDismiss = { naming = false },
        )
    }
}

@Composable
private fun FoldersContent(state: OrganiseUiState, onToggle: (String) -> Unit, onNew: () -> Unit, onDone: () -> Unit) {
    val palette = CommunisTheme.palette
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = CommunisTheme.spacing.xs)) {
        Box(Modifier.weight(1f)) { SheetTitle(stringResource(R.string.folders_sheet_title)) }
        TextButton(onClick = onDone) {
            Text(stringResource(R.string.folders_done), style = CommunisTheme.type.link, color = palette.accentText)
        }
    }
    Column(Modifier.heightIn(max = CommunisTheme.sizes.heroWithHighlight).verticalScroll(rememberScrollState())) {
        state.folders.forEach { folder ->
            val stateLabel = stringResource(if (folder.checked) R.string.folder_in else R.string.folder_not_in)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = CommunisTheme.sizes.touchTarget + CommunisTheme.spacing.xs)
                    .toggleable(value = folder.checked, role = Role.Checkbox, onValueChange = { onToggle(folder.id) })
                    .semantics { stateDescription = stateLabel }
                    .padding(horizontal = CommunisTheme.spacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (folder.builtIn) CommunisIcons.Comfort else CommunisIcons.Folder, contentDescription = null, tint = palette.muted, modifier = Modifier.size(CommunisTheme.sizes.icon))
                Spacer(Modifier.width(CommunisTheme.spacing.md))
                Text(
                    folder.name,
                    style = CommunisTheme.typography.bodyLarge,
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (folder.checked) {
                    Icon(CommunisIcons.Check, contentDescription = null, tint = palette.accentText, modifier = Modifier.size(CommunisTheme.sizes.icon))
                }
            }
        }
    }
    SheetRow(CommunisIcons.Plus, stringResource(R.string.folders_new), iconTint = palette.accentText, textColor = palette.accentText, onClick = onNew)
}

/** "Add to diary…" (#233): Others (no diary, #245) and each diary, one choice; a tap moves the entry and closes. */
@Composable
private fun DiariesContent(state: OrganiseUiState, onPick: (String?) -> Unit) {
    val palette = CommunisTheme.palette
    SheetTitle(stringResource(R.string.diary_section))
    Column(Modifier.selectableGroup()) {
        (listOf<DiaryPick?>(null) + state.diaries).forEach { d ->
            val selected = d?.id == state.diaryId
            val label = when {
                d == null -> stringResource(R.string.diary_others)
                d.hidden -> stringResource(R.string.diary_hidden_name, d.name)
                else -> d.name
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = CommunisTheme.sizes.touchTarget + CommunisTheme.spacing.xs)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onPick(d?.id) })
                    .padding(horizontal = CommunisTheme.spacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(CommunisIcons.Diary, contentDescription = null, tint = palette.muted, modifier = Modifier.size(CommunisTheme.sizes.icon))
                Spacer(Modifier.width(CommunisTheme.spacing.md))
                Text(label, style = CommunisTheme.typography.bodyLarge, color = palette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (selected) Icon(CommunisIcons.Check, contentDescription = null, tint = palette.accentText, modifier = Modifier.size(CommunisTheme.sizes.icon))
            }
        }
    }
}

@Composable
private fun SheetRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    iconTint: Color = CommunisTheme.palette.muted,
    textColor: Color = CommunisTheme.palette.ink,
) {
    Surface(onClick = onClick, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .heightIn(min = CommunisTheme.sizes.touchTarget + CommunisTheme.spacing.xs)
                .padding(horizontal = CommunisTheme.spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(CommunisTheme.sizes.icon))
            Spacer(Modifier.width(CommunisTheme.spacing.md))
            Text(label, style = CommunisTheme.typography.bodyLarge, color = textColor)
        }
    }
}

private val previewState = OrganiseUiState(
    sheet = OrganiseSheet.Actions,
    entryId = "e",
    title = "Frieren, episode 10",
    pinned = true,
    contextFolderId = "f1",
    contextFolderName = "Anime",
    folders = listOf(FolderChoice("comfort", "Comfort pile", false, builtIn = true), FolderChoice("f1", "Anime", true), FolderChoice("f2", "Rewatch", false), FolderChoice("f3", "2026", true)),
)

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ActionsSheetDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.raised) { Column { ActionsContent(previewState, {}, {}, {}, {}) } }
    }
}

@Preview(showBackground = true)
@Composable
private fun FoldersSheetLightPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.raised) { Column { FoldersContent(previewState, {}, {}, {}) } }
    }
}
