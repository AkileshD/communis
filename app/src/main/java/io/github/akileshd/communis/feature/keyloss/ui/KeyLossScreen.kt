package io.github.akileshd.communis.feature.keyloss.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.GateMessage

/**
 * Shown instead of the app when the journal can't be decrypted (DECISIONS.md #55): explains what
 * happened and offers restore from a backup file as the only action. Nothing is ever deleted.
 * Restore (#195) first shows [KeyLossNotice].
 */
@Composable
fun KeyLossScreen(modifier: Modifier = Modifier, restoreAvailable: Boolean = true, onRestore: () -> Unit = {}, onAutoRestore: (() -> Unit)? = null) {
    GateMessage(
        title = stringResource(R.string.keyloss_title),
        paragraphs = listOf(stringResource(R.string.keyloss_body), stringResource(R.string.keyloss_kept)),
        action = stringResource(R.string.keyloss_restore),
        actionEnabled = restoreAvailable,
        onAction = onRestore,
        modifier = modifier,
        secondary = onAutoRestore?.let { stringResource(R.string.auto_restore) },
        onSecondary = { onAutoRestore?.invoke() },
    )
}

/** Before the restore flow: what restoring from here does (#195). */
@Composable
fun KeyLossNotice(onContinue: () -> Unit, modifier: Modifier = Modifier) {
    GateMessage(
        title = stringResource(R.string.keyloss_restore),
        paragraphs = listOf(stringResource(R.string.keyloss_restore_notice)),
        action = stringResource(R.string.keyloss_continue),
        onAction = onContinue,
        modifier = modifier,
    )
}

/** Any other failure to open the journal: nothing deleted, retry offered. */
@Composable
fun DatabaseFailedScreen(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    GateMessage(
        title = stringResource(R.string.dbfail_title),
        paragraphs = listOf(stringResource(R.string.dbfail_body)),
        action = stringResource(R.string.dbfail_retry),
        onAction = onRetry,
        modifier = modifier,
    )
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun KeyLossPreview() {
    CommunisTheme { KeyLossScreen() }
}

@Preview(showBackground = true, heightDp = 700, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DatabaseFailedPreview() {
    CommunisTheme(darkTheme = true) { DatabaseFailedScreen(onRetry = {}) }
}
