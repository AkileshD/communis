package io.github.akileshd.communis.feature.backup.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.common.rememberOwnScreenLauncher
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.PrimaryButton
import io.github.akileshd.communis.feature.backup.domain.MergeSummary

/**
 * Restore screen (DESIGN.md → Phase 5 → Restore). [keyLoss]: from the key-loss screen (#195): the
 * unreadable journal is set aside on Add and [onDone] goes back through the gate.
 */
@Composable
fun RestoreRoute(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    keyLoss: Boolean = false,
    onDone: () -> Unit = onClose,
    viewModel: RestoreViewModel = hiltViewModel(),
) {
    val phase by viewModel.phase.collectAsStateWithLifecycle()
    // Not saveable: a password never goes into the saved instance state.
    val password = remember { TextFieldState() }
    DisposableEffect(Unit) { onDispose { password.wipe() } }
    val pick = rememberOwnScreenLauncher(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.picked(uri.toString())
    }
    BackHandler(enabled = phase is RestorePhase.Checking || phase is RestorePhase.Adding) {
        if (phase is RestorePhase.Checking) viewModel.stopChecking()
    }
    RestoreScreen(
        phase = phase,
        password = password,
        onChoose = {
            try {
                pick.launch(arrayOf(ANY_TYPE))
            } catch (e: ActivityNotFoundException) {
                viewModel.retry(RestorePhase.Error(RestoreError.Unreadable, null))
            }
        },
        onOpen = {
            if (password.text.isNotEmpty()) {
                val chars = password.toChars()
                password.wipe()
                viewModel.open(chars, keyLoss)
            }
        },
        onAdd = { viewModel.add(keyLoss) },
        onCancelSummary = viewModel::cancelSummary,
        onRetry = viewModel::retry,
        onClose = onClose,
        onDone = onDone,
        modifier = modifier,
    )
}

@Composable
fun RestoreScreen(
    phase: RestorePhase,
    password: TextFieldState,
    onChoose: () -> Unit,
    onOpen: () -> Unit,
    onAdd: () -> Unit,
    onCancelSummary: () -> Unit,
    onRetry: (RestorePhase) -> Unit,
    onClose: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = CommunisTheme.spacing
    val busy = phase is RestorePhase.Checking || phase is RestorePhase.Adding
    val finished = phase is RestorePhase.Added
    BackupPage(
        title = stringResource(R.string.restore_title),
        onBack = when {
            busy -> null
            finished -> onDone
            else -> onClose
        },
        modifier = modifier,
    ) {
        when (phase) {
            RestorePhase.Pick -> {
                Paragraph(stringResource(R.string.restore_body))
                Spacer(Modifier.height(spacing.md))
                PrimaryButton(stringResource(R.string.restore_choose), onChoose)
            }
            is RestorePhase.Password -> {
                Paragraph(stringResource(R.string.restore_body))
                phase.name?.let {
                    QuietLine(it)
                    Spacer(Modifier.height(spacing.md))
                }
                PasswordField(password, stringResource(R.string.backup_password), imeAction = ImeAction.Done, onDone = onOpen)
                Spacer(Modifier.height(spacing.md))
                PrimaryButton(stringResource(R.string.restore_open), onOpen)
                QuietButton(stringResource(R.string.restore_choose_other), onChoose)
            }
            is RestorePhase.Checking -> ProgressBlock(stringResource(R.string.restore_checking), phase.done, phase.total)
            is RestorePhase.Summary -> {
                val s = phase.summary
                if (s.nothingToAdd) {
                    StatusLine(stringResource(R.string.restore_nothing))
                    Spacer(Modifier.height(spacing.lg))
                    PrimaryButton(stringResource(R.string.backup_done), onCancelSummary)
                } else {
                    SummaryText(summaryLine(s))
                    if (s.entriesAlreadyHere > 0) {
                        QuietLine(pluralStringResource(R.plurals.restore_already_here, s.entriesAlreadyHere, s.entriesAlreadyHere))
                    }
                    if (s.entriesOutOfDiary > 0) {
                        QuietLine(pluralStringResource(R.plurals.restore_out_of_diary, s.entriesOutOfDiary, s.entriesOutOfDiary))
                    }
                    Spacer(Modifier.height(spacing.lg))
                    PrimaryButton(stringResource(R.string.restore_add), onAdd)
                    QuietButton(stringResource(R.string.backup_cancel), onCancelSummary)
                }
            }
            RestorePhase.Adding -> StatusLine(stringResource(R.string.restore_adding))
            is RestorePhase.Added -> {
                val n = phase.summary.entries
                StatusLine(if (n > 0) pluralStringResource(R.plurals.restore_added, n, n) else stringResource(R.string.restore_added_other))
                Spacer(Modifier.height(spacing.lg))
                PrimaryButton(stringResource(R.string.backup_done), onDone)
            }
            is RestorePhase.Error -> {
                StatusLine(stringResource(phase.error.message()), isError = true)
                Spacer(Modifier.height(spacing.lg))
                val retry = phase.retry
                if (retry != null) {
                    PrimaryButton(stringResource(R.string.restore_try_again), { onRetry(retry) })
                    QuietButton(stringResource(R.string.backup_done), onClose)
                } else {
                    PrimaryButton(stringResource(R.string.backup_done), onClose)
                }
            }
        }
    }
}

@Composable
private fun SummaryText(line: String) {
    androidx.compose.material3.Text(line, style = CommunisTheme.type.body, color = CommunisTheme.palette.reading)
    Spacer(Modifier.height(CommunisTheme.spacing.xs))
}

/** "12 entries · 2 drafts · 1 folder · 30 pictures · 4 voice notes · 2 drawings", zeros left out. */
@Composable
private fun summaryLine(s: MergeSummary): String = listOf(
    R.plurals.summary_entries to s.entries,
    R.plurals.summary_drafts to s.drafts,
    R.plurals.summary_folders to s.folders,
    R.plurals.summary_diaries to s.diaries,
    R.plurals.summary_pictures to s.images,
    R.plurals.summary_voice_notes to s.audio,
    R.plurals.summary_drawings to s.drawings,
).filter { it.second > 0 }
    .map { (res, n) -> pluralStringResource(res, n, n) }
    .joinToString(stringResource(R.string.summary_separator))

private fun RestoreError.message(): Int = when (this) {
    RestoreError.WrongPassword -> R.string.restore_error_password
    RestoreError.Damaged -> R.string.restore_error_damaged
    RestoreError.TooLarge -> R.string.restore_error_too_large
    RestoreError.NotABackup -> R.string.restore_error_not_backup
    RestoreError.Newer -> R.string.restore_error_newer
    RestoreError.NoSpace -> R.string.restore_error_no_space
    RestoreError.Unreadable -> R.string.restore_error_unreadable
    RestoreError.AddFailed -> R.string.restore_error_add_failed
    RestoreError.NotMoved -> R.string.restore_error_not_moved
}

/** A `.communis` file has no registered type, so any file may be chosen; the checks decide. */
private const val ANY_TYPE = "*/*"

private val previewSummary = MergeSummary(entries = 12, drafts = 2, folders = 1, images = 30, audio = 4, drawings = 2, entriesAlreadyHere = 5)

@Preview(showBackground = true, heightDp = 760)
@Composable
private fun RestoreSummaryPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) {
            RestoreScreen(RestorePhase.Summary(previewSummary), TextFieldState(), {}, {}, {}, {}, {}, {}, {})
        }
    }
}

@Preview(showBackground = true, heightDp = 760, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES, fontScale = 2f)
@Composable
private fun RestoreErrorPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) {
            RestoreScreen(RestorePhase.Error(RestoreError.WrongPassword, RestorePhase.Pick), TextFieldState(), {}, {}, {}, {}, {}, {}, {})
        }
    }
}
