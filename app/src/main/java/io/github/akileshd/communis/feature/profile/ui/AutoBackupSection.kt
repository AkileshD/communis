package io.github.akileshd.communis.feature.profile.ui

import android.content.ActivityNotFoundException
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.common.rememberOwnScreenLauncher
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.CommunisSheet
import io.github.akileshd.communis.core.designsystem.component.SheetTitle
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.feature.backup.auto.data.AutoStatusKind
import io.github.akileshd.communis.feature.backup.auto.domain.AutoInterval
import io.github.akileshd.communis.feature.backup.auto.ui.AutoFlowMode
import io.github.akileshd.communis.feature.backup.auto.ui.AutoSettingsUi
import io.github.akileshd.communis.feature.backup.auto.ui.KeepScreenOn
import io.github.akileshd.communis.feature.backup.auto.ui.autoStatusText
import io.github.akileshd.communis.feature.backup.auto.ui.label
import io.github.akileshd.communis.feature.backup.auto.ui.progressText

/** What the automatic-backup rows can do (B4). */
class AutoBackupActions(
    val open: (AutoFlowMode) -> Unit = {},
    val restore: () -> Unit = {},
    val setInterval: (AutoInterval) -> Unit = {},
    val setIncludeVoice: (Boolean) -> Unit = {},
    val backUpNow: () -> Unit = {},
    val pickFolderAgain: (String) -> Unit = {},
    val turnOff: (deleteFiles: Boolean) -> Unit = {},
)

/** Automatic backups' rows in Settings → Backup, after Restore from a backup (B4). */
@Composable
internal fun AutoBackupSection(state: AutoSettingsUi, actions: AutoBackupActions) {
    val palette = CommunisTheme.palette
    val divider: @Composable () -> Unit = { HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = palette.hairline) }
    var choosingInterval by rememberSaveable { mutableStateOf(false) }
    var turningOff by rememberSaveable { mutableStateOf(false) }
    val picker = rememberOwnScreenLauncher(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let { actions.pickFolderAgain(it.toString()) } }
    KeepScreenOn(state.progress != null)
    SwitchRow(
        title = stringResource(R.string.auto_title),
        hint = stringResource(R.string.auto_hint),
        checked = state.enabled,
        onChange = { on -> if (on) actions.open(AutoFlowMode.Setup) else turningOff = true },
    )
    divider()
    if (state.enabled) {
        ValueRow(stringResource(R.string.auto_how_often), stringResource(state.interval.label())) { choosingInterval = true }
        divider()
        SwitchRow(stringResource(R.string.auto_voice), stringResource(R.string.auto_voice_hint), state.includeVoice, actions.setIncludeVoice)
        divider()
        ValueRow(stringResource(R.string.auto_folder), state.folderName ?: stringResource(R.string.auto_folder_unknown)) {
            try {
                picker.launch(null)
            } catch (e: ActivityNotFoundException) {
                // No document picker: the row does nothing.
            }
        }
        divider()
        if (state.status.kind == AutoStatusKind.KeyLost) {
            LinkRow(stringResource(R.string.auto_resume_title)) { actions.open(AutoFlowMode.Resume) }
            divider()
        }
        LinkRow(stringResource(R.string.auto_back_up_now)) { if (state.progress == null) actions.backUpNow() }
        divider()
        LinkRow(stringResource(R.string.auto_check)) { actions.open(AutoFlowMode.Check) }
        divider()
        LinkRow(stringResource(R.string.auto_start_over)) { actions.open(AutoFlowMode.StartOver) }
        divider()
    }
    LinkRow(stringResource(R.string.auto_restore), actions.restore)
    divider()
    if (state.enabled || state.progress != null) {
        Spacer(Modifier.height(CommunisTheme.spacing.sm))
        Text(
            state.progress?.let { progressText(it) } ?: autoStatusText(state.status),
            style = CommunisTheme.type.meta,
            color = if (state.status.kind in PROBLEMS && state.progress == null) palette.error else palette.faint,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    if (choosingInterval) {
        IntervalSheet(state.interval, onSelect = {
            actions.setInterval(it)
            choosingInterval = false
        }, onDismiss = { choosingInterval = false })
    }
    if (turningOff) {
        TurnOffDialog(onChoose = { delete ->
            turningOff = false
            actions.turnOff(delete)
        }, onDismiss = { turningOff = false })
    }
}

private val PROBLEMS = setOf(AutoStatusKind.FolderLost, AutoStatusKind.KeyLost, AutoStatusKind.Failed, AutoStatusKind.TooLarge)

@Composable
private fun IntervalSheet(selected: AutoInterval, onSelect: (AutoInterval) -> Unit, onDismiss: () -> Unit) {
    val palette = CommunisTheme.palette
    val spacing = CommunisTheme.spacing
    CommunisSheet(onDismiss) {
        SheetTitle(stringResource(R.string.auto_how_often))
        Column(Modifier.selectableGroup()) {
            AutoInterval.entries.forEach { option ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = CommunisTheme.sizes.touchTarget + spacing.xs)
                        .selectable(selected = option == selected, role = Role.RadioButton, onClick = { onSelect(option) })
                        .padding(horizontal = spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(option.label()), style = CommunisTheme.typography.bodyLarge, color = palette.ink, modifier = Modifier.weight(1f))
                    if (option == selected) {
                        Icon(CommunisIcons.Check, contentDescription = null, tint = palette.accentText, modifier = Modifier.size(CommunisTheme.sizes.icon))
                    }
                }
            }
        }
    }
}

/** "Keep the backups in the folder" is the default (B4). */
@Composable
private fun TurnOffDialog(onChoose: (deleteFiles: Boolean) -> Unit, onDismiss: () -> Unit) {
    val palette = CommunisTheme.palette
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.raised,
        titleContentColor = palette.ink,
        textContentColor = palette.muted,
        shape = CommunisTheme.shapes.large,
        title = { Text(stringResource(R.string.auto_off_title), style = CommunisTheme.typography.titleLarge) },
        text = { Text(stringResource(R.string.auto_off_body), style = CommunisTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = { onChoose(false) }) {
                Text(stringResource(R.string.auto_off_keep), style = CommunisTheme.typography.labelLarge, color = palette.accentText)
            }
        },
        dismissButton = {
            TextButton(onClick = { onChoose(true) }) {
                Text(stringResource(R.string.auto_off_delete), style = CommunisTheme.typography.labelLarge, color = palette.error)
            }
        },
    )
}
