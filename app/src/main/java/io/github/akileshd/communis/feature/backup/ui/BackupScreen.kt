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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.common.rememberOwnScreenLauncher
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.PrimaryButton
import io.github.akileshd.communis.feature.backup.domain.BackupPassword

/** Back up screen (DESIGN.md → Phase 5 → Back up). */
@Composable
fun BackupRoute(onClose: () -> Unit, modifier: Modifier = Modifier, viewModel: BackupViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Not saveable: a password never goes into the saved instance state.
    val password = remember { TextFieldState() }
    val again = remember { TextFieldState() }
    var problem by rememberSaveable { mutableStateOf<BackupPassword.Problem?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            password.wipe()
            again.wipe()
        }
    }
    val save = rememberOwnScreenLauncher(ActivityResultContracts.CreateDocument(MIME)) { uri ->
        if (uri == null) return@rememberOwnScreenLauncher
        if (BackupPassword.check(password.text, again.text) != null) {
            // The fields were emptied while the save screen was up (the process was restarted).
            viewModel.discard(uri.toString())
            return@rememberOwnScreenLauncher
        }
        val chars = password.toChars()
        password.wipe()
        again.wipe()
        viewModel.start(uri.toString(), chars)
    }
    BackHandler(enabled = state.phase is BackupPhase.Running) { viewModel.cancel() }
    BackupScreen(
        state = state,
        password = password,
        again = again,
        problem = problem,
        onChoose = {
            problem = BackupPassword.check(password.text, again.text)
            if (problem == null) {
                try {
                    save.launch(state.suggestedName)
                } catch (e: ActivityNotFoundException) {
                    problem = null
                }
            }
        },
        onCancel = viewModel::cancel,
        onClose = onClose,
        modifier = modifier,
    )
}

@Composable
fun BackupScreen(
    state: BackupUiState,
    password: TextFieldState,
    again: TextFieldState,
    problem: BackupPassword.Problem?,
    onChoose: () -> Unit,
    onCancel: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val phase = state.phase
    BackupPage(
        title = stringResource(R.string.backup_title),
        onBack = if (phase is BackupPhase.Running) null else onClose,
        modifier = modifier,
    ) {
        when (phase) {
            BackupPhase.Form -> {
                Paragraph(stringResource(R.string.backup_body))
                PasswordField(
                    password,
                    stringResource(R.string.backup_password),
                    error = if (problem == BackupPassword.Problem.TooShort) stringResource(R.string.backup_error_short) else null,
                )
                PasswordField(
                    again,
                    stringResource(R.string.backup_password_again),
                    error = if (problem == BackupPassword.Problem.Mismatch) stringResource(R.string.backup_error_mismatch) else null,
                    imeAction = ImeAction.Done,
                    onDone = onChoose,
                )
                QuietLine(stringResource(R.string.backup_no_recovery))
                Spacer(Modifier.height(CommunisTheme.spacing.lg))
                PrimaryButton(stringResource(R.string.backup_choose), onChoose)
            }
            is BackupPhase.Running -> {
                ProgressBlock(stringResource(R.string.backup_running), phase.done, phase.total)
                QuietButton(stringResource(R.string.backup_cancel), onCancel)
            }
            is BackupPhase.Done -> {
                StatusLine(stringResource(R.string.backup_done_title))
                phase.name?.let { QuietLine(it) }
                Spacer(Modifier.height(CommunisTheme.spacing.lg))
                PrimaryButton(stringResource(R.string.backup_done), onClose)
            }
            is BackupPhase.Cancelled -> {
                StatusLine(stringResource(R.string.backup_cancelled))
                if (!phase.removed) QuietLine(stringResource(R.string.backup_incomplete))
                Spacer(Modifier.height(CommunisTheme.spacing.lg))
                PrimaryButton(stringResource(R.string.backup_done), onClose)
            }
            is BackupPhase.Failed -> {
                StatusLine(stringResource(R.string.backup_failed), isError = true)
                if (!phase.removed) QuietLine(stringResource(R.string.backup_incomplete))
                Spacer(Modifier.height(CommunisTheme.spacing.lg))
                PrimaryButton(stringResource(R.string.backup_done), onClose)
            }
        }
    }
}

/** No registered type for `.communis`; the name carries the extension (#192). */
private const val MIME = "application/octet-stream"

@Preview(showBackground = true, heightDp = 760)
@Composable
private fun BackupFormPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) {
            BackupScreen(BackupUiState(), TextFieldState("short"), TextFieldState(), BackupPassword.Problem.TooShort, {}, {}, {})
        }
    }
}

@Preview(showBackground = true, heightDp = 760, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES, fontScale = 2f)
@Composable
private fun BackupRunningPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) {
            BackupScreen(BackupUiState(phase = BackupPhase.Running(1_240, 3_800)), TextFieldState(), TextFieldState(), null, {}, {}, {})
        }
    }
}
