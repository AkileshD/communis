package io.github.akileshd.communis.feature.backup.auto.ui

import android.content.ActivityNotFoundException
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.common.rememberOwnScreenLauncher
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.PrimaryButton
import io.github.akileshd.communis.core.designsystem.component.rememberDateFormatter
import io.github.akileshd.communis.core.designsystem.component.rememberDateTimeFormatter
import io.github.akileshd.communis.feature.backup.auto.data.AutoFailure
import io.github.akileshd.communis.feature.backup.auto.data.AutoProgress
import io.github.akileshd.communis.feature.backup.auto.data.AutoStatus
import io.github.akileshd.communis.feature.backup.auto.data.AutoStatusKind
import io.github.akileshd.communis.feature.backup.auto.domain.AutoInterval
import io.github.akileshd.communis.feature.backup.domain.BackupPassword
import io.github.akileshd.communis.feature.backup.ui.BackupPage
import io.github.akileshd.communis.feature.backup.ui.Paragraph
import io.github.akileshd.communis.feature.backup.ui.PasswordField
import io.github.akileshd.communis.feature.backup.ui.QuietButton
import io.github.akileshd.communis.feature.backup.ui.QuietLine
import io.github.akileshd.communis.feature.backup.ui.StatusLine
import io.github.akileshd.communis.feature.backup.ui.toChars
import io.github.akileshd.communis.feature.backup.ui.wipe
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId

// ── Shared words ──────────────────────────────────────────────────────────────────────────

fun AutoInterval.label(): Int = when (this) {
    AutoInterval.DAILY -> R.string.auto_daily
    AutoInterval.EVERY_3_DAYS -> R.string.auto_every_3_days
    AutoInterval.WEEKLY -> R.string.auto_weekly
}

/** "Saving photos… 34 of 120", "Checking the backup…", "Restoring…" (B9). */
@Composable
fun progressText(p: AutoProgress): String {
    val n = remember { NumberFormat.getIntegerInstance() }
    return when (p) {
        AutoProgress.Preparing -> stringResource(R.string.auto_progress_preparing)
        is AutoProgress.SavingPhotos -> stringResource(R.string.auto_progress_saving, n.format(p.done), n.format(p.total))
        AutoProgress.Checking -> stringResource(R.string.auto_progress_checking)
        AutoProgress.Restoring -> stringResource(R.string.auto_progress_restoring)
    }
}

@Composable
private fun dateText(millis: Long): String = rememberDateFormatter().format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

/** Date and time: several automatic backups can share a day (a restore's safety copy always does). */
@Composable
private fun dateTimeText(millis: Long): String = rememberDateTimeFormatter().format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

@Composable
private fun sizeText(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

/** The status line under the rows (B4). */
@Composable
fun autoStatusText(status: AutoStatus): String {
    val at = status.atMillis
    return when (status.kind) {
        AutoStatusKind.None -> stringResource(R.string.auto_status_none)
        AutoStatusKind.Saved -> if (at == null) {
            stringResource(R.string.auto_status_none)
        } else if (status.count > 0) {
            stringResource(R.string.auto_status_saved_no_voice, dateText(at), sizeText(status.bytes))
        } else {
            stringResource(R.string.auto_status_saved, dateText(at), sizeText(status.bytes))
        }
        AutoStatusKind.Unchanged -> stringResource(R.string.auto_status_unchanged, dateText(at ?: 0))
        AutoStatusKind.FolderLost -> stringResource(R.string.auto_status_folder)
        AutoStatusKind.KeyLost -> stringResource(R.string.auto_status_key)
        AutoStatusKind.LeftOutVoice -> pluralStringResource(R.plurals.auto_status_left_voice, status.count, status.count)
        AutoStatusKind.LeftOutPhotos -> pluralStringResource(R.plurals.auto_status_left_photos, status.count, status.count)
        AutoStatusKind.NearCeiling -> stringResource(R.string.auto_status_near, sizeText(status.bytes))
        AutoStatusKind.TooLarge -> stringResource(R.string.auto_status_too_large)
        AutoStatusKind.Failed -> stringResource(R.string.auto_status_failed, stringResource(status.failure.reason()))
    }
}

private fun AutoFailure?.reason(): Int = when (this) {
    AutoFailure.FolderUnreachable -> R.string.auto_reason_folder
    AutoFailure.NoSpace -> R.string.auto_reason_space
    AutoFailure.MissingFile -> R.string.auto_reason_missing
    AutoFailure.Damaged -> R.string.auto_reason_damaged
    AutoFailure.Other, null -> R.string.auto_reason_other
}

/** `FLAG_KEEP_SCREEN_ON` only while working (B9). */
@Composable
fun KeepScreenOn(working: Boolean) {
    val view = LocalView.current
    DisposableEffect(working) {
        view.keepScreenOn = working
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
private fun rememberFolderPicker(onPicked: (String) -> Unit) = rememberOwnScreenLauncher(ActivityResultContracts.OpenDocumentTree()) { uri ->
    uri?.let { onPicked(it.toString()) }
}

// ── Turning on, Start over, Check, Resume ─────────────────────────────────────────────────

@Composable
fun AutoBackupFlowRoute(onClose: () -> Unit, modifier: Modifier = Modifier, viewModel: AutoBackupFlowViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Never saveable: a password stays out of the saved instance state (#192).
    val password = remember { TextFieldState() }
    val again = remember { TextFieldState() }
    var problem by rememberSaveable { mutableStateOf<BackupPassword.Problem?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            password.wipe()
            again.wipe()
        }
    }
    val picker = rememberFolderPicker(viewModel::onFolderPicked)
    BackHandler(enabled = state.step is AutoFlowStep.Working) {}
    AutoBackupFlowScreen(
        state = state,
        password = password,
        again = again,
        problem = problem,
        onPick = {
            try {
                picker.launch(null)
            } catch (e: ActivityNotFoundException) {
                // No document picker on this phone: the step stays as it is.
            }
        },
        onSubmit = {
            val needsTwo = state.mode == AutoFlowMode.Setup || state.mode == AutoFlowMode.StartOver
            problem = if (needsTwo) BackupPassword.check(password.text, again.text) else null
            if (problem == null && password.text.isNotEmpty()) {
                val chars = password.toChars()
                password.wipe()
                again.wipe()
                viewModel.submit(chars)
            }
        },
        onAgain = viewModel::again,
        onClose = onClose,
        modifier = modifier,
    )
}

@Composable
fun AutoBackupFlowScreen(
    state: AutoFlowUi,
    password: TextFieldState,
    again: TextFieldState,
    problem: BackupPassword.Problem?,
    onPick: () -> Unit,
    onSubmit: () -> Unit,
    onAgain: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val step = state.step
    KeepScreenOn(step is AutoFlowStep.Working)
    val title = stringResource(
        when (state.mode) {
            AutoFlowMode.Setup -> R.string.auto_title
            AutoFlowMode.StartOver -> R.string.auto_start_over
            AutoFlowMode.Check -> R.string.auto_check
            AutoFlowMode.Resume -> R.string.auto_resume_title
        },
    )
    val spacing = CommunisTheme.spacing
    BackupPage(title, onBack = if (step is AutoFlowStep.Working) null else onClose, modifier = modifier) {
        when (step) {
            AutoFlowStep.Explain, AutoFlowStep.FolderRefused -> {
                if (step == AutoFlowStep.FolderRefused) StatusLine(stringResource(R.string.auto_folder_refused), isError = true)
                Paragraph(stringResource(R.string.auto_explain))
                Paragraph(stringResource(R.string.auto_explain_folder))
                Spacer(Modifier.height(spacing.lg))
                PrimaryButton(stringResource(R.string.auto_pick_folder), onPick)
            }
            AutoFlowStep.Password -> {
                val two = state.mode == AutoFlowMode.Setup || state.mode == AutoFlowMode.StartOver
                Paragraph(
                    stringResource(
                        when (state.mode) {
                            AutoFlowMode.Setup -> R.string.auto_password_body
                            AutoFlowMode.StartOver -> R.string.auto_start_over_body
                            AutoFlowMode.Check -> R.string.auto_check_body
                            AutoFlowMode.Resume -> R.string.auto_resume_body
                        },
                    ),
                )
                PasswordField(
                    password, stringResource(R.string.backup_password),
                    error = if (problem == BackupPassword.Problem.TooShort) stringResource(R.string.backup_error_short) else null,
                    imeAction = if (two) ImeAction.Next else ImeAction.Done, onDone = onSubmit,
                )
                if (two) {
                    PasswordField(
                        again, stringResource(R.string.backup_password_again),
                        error = if (problem == BackupPassword.Problem.Mismatch) stringResource(R.string.backup_error_mismatch) else null,
                        imeAction = ImeAction.Done, onDone = onSubmit,
                    )
                    QuietLine(stringResource(R.string.backup_no_recovery))
                }
                Spacer(Modifier.height(spacing.lg))
                PrimaryButton(
                    stringResource(
                        when (state.mode) {
                            AutoFlowMode.Setup -> R.string.auto_turn_on
                            AutoFlowMode.StartOver -> R.string.auto_start_over
                            AutoFlowMode.Check -> R.string.auto_check_go
                            AutoFlowMode.Resume -> R.string.auto_resume_go
                        },
                    ),
                    onSubmit,
                )
            }
            is AutoFlowStep.Working -> {
                StatusLine(step.progress?.let { progressText(it) } ?: stringResource(if (state.mode == AutoFlowMode.Setup) R.string.auto_working_first else R.string.auto_progress_preparing))
            }
            AutoFlowStep.Done -> {
                StatusLine(
                    stringResource(
                        when (state.mode) {
                            AutoFlowMode.StartOver -> R.string.auto_start_over_done
                            AutoFlowMode.Resume -> R.string.auto_resume_done
                            else -> R.string.auto_on_done
                        },
                    ),
                )
                if (state.mode == AutoFlowMode.Setup) Paragraph(stringResource(R.string.auto_on_done_body))
                Spacer(Modifier.height(spacing.lg))
                PrimaryButton(stringResource(R.string.backup_done), onClose)
            }
            AutoFlowStep.TooLarge -> {
                StatusLine(stringResource(R.string.auto_too_large), isError = true)
                PrimaryButton(stringResource(R.string.backup_done), onClose)
            }
            AutoFlowStep.Failed -> {
                StatusLine(stringResource(if (state.mode == AutoFlowMode.StartOver) R.string.auto_start_over_failed else R.string.auto_on_failed), isError = true)
                PrimaryButton(stringResource(R.string.backup_done), onClose)
            }
            is AutoFlowStep.Checked -> {
                when (step.right) {
                    true -> StatusLine(stringResource(R.string.auto_check_right))
                    false -> StatusLine(stringResource(R.string.auto_check_wrong), isError = true)
                    null -> StatusLine(stringResource(R.string.auto_folder_unreachable), isError = true)
                }
                Spacer(Modifier.height(spacing.lg))
                PrimaryButton(stringResource(R.string.backup_done), onClose)
                if (step.right != true) QuietButton(stringResource(R.string.auto_check_go), onAgain)
            }
        }
    }
}

// ── Restore ───────────────────────────────────────────────────────────────────────────────

@Composable
fun AutoRestoreRoute(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    keyLoss: Boolean = false,
    onDone: () -> Unit = onClose,
    viewModel: AutoRestoreViewModel = hiltViewModel(),
) {
    if (keyLoss) viewModel.keyLoss = true
    val step by viewModel.uiState.collectAsStateWithLifecycle()
    val password = remember { TextFieldState() }
    DisposableEffect(Unit) { onDispose { password.wipe() } }
    val picker = rememberFolderPicker(viewModel::onFolderPicked)
    var withoutCopy by remember { mutableStateOf<SnapshotRow?>(null) }
    val working = step is AutoRestoreStep.Working
    BackHandler(enabled = working) {}
    AutoRestoreScreen(
        step = step,
        password = password,
        onPick = {
            try {
                picker.launch(null)
            } catch (e: ActivityNotFoundException) {
                // No document picker: nothing to do.
            }
        },
        onOpen = {
            if (password.text.isNotEmpty()) {
                val chars = password.toChars()
                password.wipe()
                viewModel.submitPassword(chars)
            }
        },
        onChoose = viewModel::choose,
        onRestore = { viewModel.restore(it) },
        onWithoutCopy = { withoutCopy = it },
        onCancel = viewModel::cancel,
        onBack = viewModel::back,
        onClose = onClose,
        onDone = onDone,
        modifier = modifier,
    )
    withoutCopy?.let { row ->
        val palette = CommunisTheme.palette
        AlertDialog(
            onDismissRequest = { withoutCopy = null },
            containerColor = palette.raised,
            titleContentColor = palette.ink,
            textContentColor = palette.muted,
            shape = CommunisTheme.shapes.large,
            title = { Text(stringResource(R.string.auto_restore_without_title), style = CommunisTheme.typography.titleLarge) },
            text = { Text(stringResource(R.string.auto_restore_without_body, dateTimeText(row.createdAt ?: 0)), style = CommunisTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    withoutCopy = null
                    viewModel.restore(row, skipCopy = true)
                }) { Text(stringResource(R.string.auto_restore_anyway), style = CommunisTheme.typography.labelLarge, color = palette.error) }
            },
            dismissButton = {
                TextButton(onClick = { withoutCopy = null }) {
                    Text(stringResource(R.string.backup_cancel), style = CommunisTheme.typography.labelLarge, color = palette.muted)
                }
            },
        )
    }
}

@Composable
fun AutoRestoreScreen(
    step: AutoRestoreStep,
    password: TextFieldState,
    onPick: () -> Unit,
    onOpen: () -> Unit,
    onChoose: (SnapshotRow) -> Unit,
    onRestore: (SnapshotRow) -> Unit,
    onWithoutCopy: (SnapshotRow) -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = CommunisTheme.spacing
    KeepScreenOn(step is AutoRestoreStep.Working)
    val back: (() -> Unit)? = when (step) {
        is AutoRestoreStep.Working -> null
        is AutoRestoreStep.Confirm, is AutoRestoreStep.SafetyFailed, AutoRestoreStep.Damaged -> onBack
        is AutoRestoreStep.Done -> null
        else -> onClose
    }
    BackupPage(stringResource(R.string.auto_restore), onBack = back, modifier = modifier) {
        when (step) {
            AutoRestoreStep.Opening -> StatusLine(stringResource(R.string.auto_progress_preparing))
            is AutoRestoreStep.NeedFolder -> {
                if (step.empty) StatusLine(stringResource(R.string.auto_restore_empty), isError = true)
                Paragraph(stringResource(R.string.auto_restore_pick_body))
                Spacer(Modifier.height(spacing.lg))
                PrimaryButton(stringResource(R.string.auto_restore_pick), onPick)
            }
            is AutoRestoreStep.NeedPassword -> {
                Paragraph(stringResource(R.string.auto_restore_password_body))
                PasswordField(
                    password, stringResource(R.string.backup_password),
                    error = if (step.wrong) stringResource(R.string.auto_check_wrong) else null,
                    imeAction = ImeAction.Done, onDone = onOpen,
                )
                Spacer(Modifier.height(spacing.lg))
                PrimaryButton(stringResource(R.string.auto_restore_open), onOpen)
            }
            is AutoRestoreStep.Choose -> {
                QuietLine(stringResource(R.string.auto_restore_choose))
                Spacer(Modifier.height(spacing.sm))
                HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = CommunisTheme.palette.hairline)
                step.rows.forEach { row ->
                    SnapshotRowItem(row, onClick = { onChoose(row) })
                    HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = CommunisTheme.palette.hairline)
                }
            }
            is AutoRestoreStep.Confirm -> {
                val date = dateTimeText(step.row.createdAt ?: 0)
                Paragraph(stringResource(if (step.safetyCopy) R.string.auto_restore_confirm else R.string.auto_restore_confirm_no_copy, date))
                Spacer(Modifier.height(spacing.lg))
                PrimaryButton(stringResource(R.string.auto_restore_go), { onRestore(step.row) })
                QuietButton(stringResource(R.string.backup_cancel), onBack)
            }
            is AutoRestoreStep.Working -> {
                StatusLine(step.progress?.let { progressText(it) } ?: stringResource(R.string.auto_progress_checking))
                if (step.progress != AutoProgress.Restoring) QuietButton(stringResource(R.string.backup_cancel), onCancel)
            }
            is AutoRestoreStep.SafetyFailed -> {
                StatusLine(stringResource(R.string.auto_restore_safety_failed), isError = true)
                Spacer(Modifier.height(spacing.lg))
                PrimaryButton(stringResource(R.string.backup_done), onBack)
                QuietButton(stringResource(R.string.auto_restore_without), { onWithoutCopy(step.row) })
            }
            AutoRestoreStep.Damaged -> {
                StatusLine(stringResource(R.string.auto_restore_damaged), isError = true)
                PrimaryButton(stringResource(R.string.backup_done), onBack)
            }
            is AutoRestoreStep.Done -> {
                val n = NumberFormat.getIntegerInstance().format(step.entries)
                StatusLine(pluralStringResource(R.plurals.auto_restore_done, step.entries, n, dateTimeText(step.createdAt)))
                if (step.leftOut > 0) QuietLine(pluralStringResource(R.plurals.auto_restore_left_out, step.leftOut, step.leftOut))
                Spacer(Modifier.height(spacing.lg))
                PrimaryButton(stringResource(R.string.backup_done), onDone)
            }
            AutoRestoreStep.Failed -> {
                StatusLine(stringResource(R.string.auto_restore_failed), isError = true)
                PrimaryButton(stringResource(R.string.backup_done), onClose)
            }
            AutoRestoreStep.NotMoved -> {
                StatusLine(stringResource(R.string.auto_restore_not_moved), isError = true)
                PrimaryButton(stringResource(R.string.backup_done), onClose)
            }
        }
    }
}

/** "17 Dec 2026, 09:00" · "42 entries · 120 photos · 3 voice notes"; TalkBack: "Backup from 17 Dec 2026, 09:00, 42 entries, button". */
@Composable
private fun SnapshotRowItem(row: SnapshotRow, onClick: () -> Unit) {
    val palette = CommunisTheme.palette
    val spacing = CommunisTheme.spacing
    val n = remember { NumberFormat.getIntegerInstance() }
    val date = row.createdAt?.let { dateTimeText(it) } ?: row.name
    val entries = pluralStringResource(R.plurals.auto_entries, row.entries, n.format(row.entries))
    val counts = listOf(
        entries,
        pluralStringResource(R.plurals.auto_photos, row.photos, n.format(row.photos)),
        pluralStringResource(R.plurals.auto_voice_notes, row.voiceNotes, n.format(row.voiceNotes)),
    ).joinToString(" · ")
    val spoken = stringResource(
        if (row.beforeRestore) R.string.auto_restore_row_before else R.string.auto_restore_row,
        date,
        if (row.openable) entries else stringResource(R.string.auto_restore_unopenable),
    )
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = CommunisTheme.sizes.touchTarget + spacing.md)
            .clickable(enabled = row.openable, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = spoken
                if (row.openable) role = Role.Button
            }
            .padding(vertical = spacing.sm),
    ) {
        Text(date, style = CommunisTheme.typography.titleMedium, color = if (row.openable) palette.ink else palette.faint)
        Spacer(Modifier.height(spacing.xxs))
        Text(
            when {
                !row.openable -> stringResource(R.string.auto_restore_unopenable)
                row.beforeRestore -> stringResource(R.string.auto_restore_before) + " · " + counts
                else -> counts
            },
            style = CommunisTheme.type.metaLarge,
            color = palette.muted,
        )
    }
}

// ── Previews ──────────────────────────────────────────────────────────────────────────────

private val previewRows = listOf(
    SnapshotRow("snap-20261217-090000.cms", 1_797_500_000_000L, false, 42, 120, 3, true),
    SnapshotRow("snap-20261216-090000-before-restore.cms", 1_797_400_000_000L, true, 41, 118, 3, true),
    SnapshotRow("snap-20261215-090000.cms", null, false, 0, 0, 0, false),
)

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun AutoRestoreChoosePreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) {
            AutoRestoreScreen(AutoRestoreStep.Choose(previewRows), TextFieldState(), {}, {}, {}, {}, {}, {}, {}, {}, {})
        }
    }
}

@Preview(showBackground = true, heightDp = 700, fontScale = 2f)
@Composable
private fun AutoRestoreConfirmDarkLargePreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) {
            AutoRestoreScreen(AutoRestoreStep.Confirm(previewRows.first(), true), TextFieldState(), {}, {}, {}, {}, {}, {}, {}, {}, {})
        }
    }
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun AutoSetupExplainPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) {
            AutoBackupFlowScreen(AutoFlowUi(AutoFlowMode.Setup, AutoFlowStep.Explain), TextFieldState(), TextFieldState(), null, {}, {}, {}, {})
        }
    }
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun AutoSetupPasswordDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) {
            AutoBackupFlowScreen(AutoFlowUi(AutoFlowMode.Setup, AutoFlowStep.Password), TextFieldState(), TextFieldState(), null, {}, {}, {}, {})
        }
    }
}

@Preview(showBackground = true, heightDp = 400, fontScale = 2f)
@Composable
private fun AutoWorkingLargePreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) {
            AutoRestoreScreen(AutoRestoreStep.Working(AutoProgress.SavingPhotos(34, 120)), TextFieldState(), {}, {}, {}, {}, {}, {}, {}, {}, {})
        }
    }
}
