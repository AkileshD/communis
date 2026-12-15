package io.github.akileshd.communis.feature.lock.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.GateMessage
import io.github.akileshd.communis.feature.lock.domain.LockView
import kotlinx.coroutines.flow.first

/**
 * In front of the app shell while locked (DECISIONS.md #191, DESIGN.md → Phase 5). The prompt
 * opens by itself once per arrival, after the window is resumed; Unlock opens it again.
 */
@Composable
fun LockRoute(state: LockUiState, viewModel: LockViewModel, modifier: Modifier = Modifier) {
    val prompt = rememberUnlockPrompt(viewModel::onPromptResult)
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val canPrompt = state.view == LockView.Locked && state.hasScreenLock
    LaunchedEffect(state.promptRequest, canPrompt) {
        if (!canPrompt) return@LaunchedEffect
        lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
        prompt.show()
    }
    LockScreen(
        state = state,
        onUnlock = prompt::show,
        onRetry = viewModel::retry,
        onOpenSecuritySettings = {
            try {
                context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            } catch (e: ActivityNotFoundException) {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        },
        modifier = modifier,
    )
}

@Composable
fun LockScreen(
    state: LockUiState,
    onUnlock: () -> Unit,
    onRetry: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.lock_title)
    when {
        state.view == LockView.ReadError -> GateMessage(
            title = title,
            paragraphs = listOf(stringResource(R.string.lock_read_error)),
            action = stringResource(R.string.lock_try_again),
            onAction = onRetry,
            showLogo = true,
            modifier = modifier,
        )
        !state.hasScreenLock -> GateMessage(
            title = title,
            paragraphs = listOf(stringResource(R.string.lock_no_screen_lock)),
            action = stringResource(R.string.lock_open_security),
            onAction = onOpenSecuritySettings,
            showLogo = true,
            modifier = modifier,
        )
        else -> GateMessage(
            title = title,
            paragraphs = emptyList(),
            action = stringResource(R.string.lock_unlock),
            onAction = onUnlock,
            showLogo = true,
            modifier = modifier,
        )
    }
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun LockScreenPreview() {
    CommunisTheme(darkTheme = false) { LockScreen(LockUiState(LockView.Locked), {}, {}, {}) }
}

@Preview(showBackground = true, heightDp = 700, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES, fontScale = 2f)
@Composable
private fun LockScreenNoScreenLockPreview() {
    CommunisTheme(darkTheme = true) { LockScreen(LockUiState(LockView.Locked, hasScreenLock = false), {}, {}, {}) }
}
