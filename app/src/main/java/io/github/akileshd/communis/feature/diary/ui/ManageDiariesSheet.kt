package io.github.akileshd.communis.feature.diary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.zIndex
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.CommunisMenu
import io.github.akileshd.communis.core.designsystem.component.CommunisMenuItem
import io.github.akileshd.communis.core.designsystem.component.CommunisSheet
import io.github.akileshd.communis.core.designsystem.component.SheetTitle
import io.github.akileshd.communis.core.designsystem.component.TextAction
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.domain.model.DiaryName
import io.github.akileshd.communis.domain.model.DiarySummary
import io.github.akileshd.communis.feature.folders.ui.NameDialog

/**
 * "Your diaries" (#233, #234): every diary with its count. Built-ins can be hidden or shown; your
 * own can be renamed and deleted; hold and drag to reorder (TalkBack: Move up / Move down).
 */
@Composable
fun ManageDiariesSheet(
    diaries: List<DiarySummary>,
    onDismiss: () -> Unit,
    onCreate: suspend (String) -> Int?,
    onRename: suspend (String, String) -> Int?,
    onDelete: (String) -> Unit,
    onSetHidden: (String, Boolean) -> Unit,
    onReorder: (List<String>) -> Unit,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    CommunisSheet(onDismiss) {
        ManageDiariesContent(
            diaries = diaries,
            onAdd = { adding = true },
            onRename = { renaming = it },
            onDelete = { deleting = it },
            onSetHidden = onSetHidden,
            onReorder = onReorder,
        )
    }
    if (adding) {
        NameDialog(
            title = stringResource(R.string.diary_new_title),
            confirmLabel = stringResource(R.string.folder_name_create),
            initial = "",
            hint = stringResource(R.string.folder_name_hint),
            onSubmit = onCreate,
            onDismiss = { adding = false },
        )
    }
    diaries.firstOrNull { it.diary.id == renaming }?.let { s ->
        NameDialog(
            title = stringResource(R.string.diary_rename_title),
            confirmLabel = stringResource(R.string.diary_rename),
            initial = s.diary.name,
            hint = stringResource(R.string.folder_name_hint),
            onSubmit = { onRename(s.diary.id, it) },
            onDismiss = { renaming = null },
        )
    }
    diaries.firstOrNull { it.diary.id == deleting }?.let { s ->
        DeleteDiaryDialog(
            name = s.diary.name,
            count = s.entryCount,
            onConfirm = {
                deleting = null
                onDelete(s.diary.id)
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
internal fun ManageDiariesContent(
    diaries: List<DiarySummary>,
    onAdd: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: (String) -> Unit,
    onSetHidden: (String, Boolean) -> Unit,
    onReorder: (List<String>) -> Unit,
) {
    val spacing = CommunisTheme.spacing
    // The order while dragging; it follows the database whenever that changes.
    val order = remember(diaries) { diaries.map { it.diary.id }.toMutableStateList() }
    val byId = diaries.associateBy { it.diary.id }
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableMapOf<String, Int>() }
    val latestReorder by rememberUpdatedState(onReorder)
    fun move(id: String, by: Int) {
        val from = order.indexOf(id)
        val to = from + by
        if (from < 0 || to !in order.indices) return
        order.add(to, order.removeAt(from))
    }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        SheetTitle(stringResource(R.string.diary_manage_title))
        Text(
            text = stringResource(R.string.diary_reorder_hint),
            style = CommunisTheme.type.meta,
            color = CommunisTheme.palette.faint,
            modifier = Modifier.padding(horizontal = spacing.lg),
        )
        order.forEachIndexed { index, id ->
            val s = byId[id] ?: return@forEachIndexed
            val moveUp = stringResource(R.string.diary_move_up)
            val moveDown = stringResource(R.string.diary_move_down)
            DiaryManageRow(
                summary = s,
                onRename = { onRename(id) },
                onDelete = { onDelete(id) },
                onSetHidden = { onSetHidden(id, it) },
                modifier = Modifier
                    .zIndex(if (dragging == id) 1f else 0f)
                    .graphicsLayer { translationY = if (dragging == id) offset else 0f }
                    .onSizeChanged { heights[id] = it.height }
                    .pointerInput(id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                dragging = id
                                offset = 0f
                            },
                            onDragEnd = {
                                dragging = null
                                offset = 0f
                                latestReorder(order.toList())
                            },
                            onDragCancel = {
                                dragging = null
                                offset = 0f
                            },
                        ) { change, amount ->
                            change.consume()
                            offset += amount.y
                            val i = order.indexOf(id)
                            val h = (heights[id] ?: 1).toFloat()
                            if (offset > h / 2 && i < order.lastIndex) {
                                move(id, 1)
                                offset -= h
                            } else if (offset < -h / 2 && i > 0) {
                                move(id, -1)
                                offset += h
                            }
                        }
                    }
                    .semantics {
                        customActions = buildList {
                            if (index > 0) add(CustomAccessibilityAction(moveUp) { move(id, -1); latestReorder(order.toList()); true })
                            if (index < order.lastIndex) add(CustomAccessibilityAction(moveDown) { move(id, 1); latestReorder(order.toList()); true })
                        }
                    },
            )
        }
        if (diaries.size < DiaryName.MAX_DIARIES) {
            TextAction(stringResource(R.string.diary_add), onAdd, Modifier.padding(horizontal = spacing.lg))
        } else {
            Text(
                text = stringResource(R.string.diary_full),
                style = CommunisTheme.typography.bodyMedium,
                color = CommunisTheme.palette.muted,
                modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.sm),
            )
        }
    }
}

@Composable
private fun DiaryManageRow(
    summary: DiarySummary,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onSetHidden: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    val d = summary.diary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.raised)
            .heightIn(min = CommunisTheme.sizes.folderRowHeight)
            .padding(start = spacing.lg, end = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(
                text = d.name,
                style = CommunisTheme.type.rowAction,
                color = if (d.hidden) palette.faint else palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val count = pluralStringResource(R.plurals.diary_entry_count, summary.entryCount, summary.entryCount)
            Text(
                text = if (d.hidden) stringResource(R.string.meta_separator, count, stringResource(R.string.diary_hidden)) else count,
                style = CommunisTheme.type.meta,
                color = palette.muted,
            )
        }
        if (d.builtIn != null) {
            val label = if (d.hidden) stringResource(R.string.diary_show) else stringResource(R.string.diary_hide)
            val spoken = if (d.hidden) stringResource(R.string.diary_show_named, d.name) else stringResource(R.string.diary_hide_named, d.name)
            TextAction(label, { onSetHidden(!d.hidden) }, Modifier.padding(horizontal = spacing.sm).semantics { this.contentDescription = spoken })
        } else {
            var menuOpen by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(CommunisIcons.More, stringResource(R.string.action_more_for, d.name), Modifier.size(CommunisTheme.sizes.icon))
                }
                CommunisMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                    CommunisMenuItem(CommunisIcons.Pencil, stringResource(R.string.diary_rename), onClick = {
                        menuOpen = false
                        onRename()
                    })
                    CommunisMenuItem(CommunisIcons.Trash, stringResource(R.string.diary_delete), destructive = true, onClick = {
                        menuOpen = false
                        onDelete()
                    })
                }
            }
        }
    }
}

@Composable
private fun DeleteDiaryDialog(name: String, count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val palette = CommunisTheme.palette
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.raised,
        titleContentColor = palette.ink,
        textContentColor = palette.muted,
        shape = CommunisTheme.shapes.large,
        title = { Text(stringResource(R.string.diary_delete_title, name), style = CommunisTheme.typography.titleLarge) },
        text = { Text(pluralStringResource(R.plurals.diary_delete_body, count, count), style = CommunisTheme.typography.bodyMedium) },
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

@Preview(showBackground = true)
@Composable
private fun ManageDiariesPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.raised) { ManageDiariesContent(previewSummaries(), {}, {}, {}, { _, _ -> }, {}) }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ManageDiariesDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.raised) { ManageDiariesContent(previewSummaries(), {}, {}, {}, { _, _ -> }, {}) }
    }
}
