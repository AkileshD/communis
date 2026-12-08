package io.github.akileshd.communis.feature.keyloss.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.layout.Box
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme

/**
 * Shown instead of the app when the journal can't be decrypted (DECISIONS.md #55): explains what
 * happened and offers restore from a backup file as the only action. Nothing is ever deleted.
 * Restore needs the backup feature (Phase 5); until then the action is shown but disabled.
 */
@Composable
fun KeyLossScreen(modifier: Modifier = Modifier, restoreAvailable: Boolean = false, onRestore: () -> Unit = {}) {
    GateMessage(
        title = stringResource(R.string.keyloss_title),
        paragraphs = listOf(stringResource(R.string.keyloss_body), stringResource(R.string.keyloss_kept)),
        action = stringResource(R.string.keyloss_restore),
        actionEnabled = restoreAvailable,
        onAction = onRestore,
        note = if (restoreAvailable) null else stringResource(R.string.keyloss_restore_later),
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
        actionEnabled = true,
        onAction = onRetry,
        note = null,
        modifier = modifier,
    )
}

@Composable
private fun GateMessage(
    title: String,
    paragraphs: List<String>,
    action: String,
    actionEnabled: Boolean,
    onAction: () -> Unit,
    note: String?,
    modifier: Modifier = Modifier,
) {
    val spacing = CommunisTheme.spacing
    val colors = CommunisTheme.colors
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = spacing.lg, vertical = spacing.xxl),
        horizontalAlignment = Alignment.Start,
    ) {
        Column(Modifier.widthIn(max = CommunisTheme.sizes.readingColumnMax)) {
            Text(title, style = CommunisTheme.typography.displaySmall, color = colors.onBackground, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(spacing.lg))
            paragraphs.forEach {
                Text(it, style = CommunisTheme.typography.bodyLarge, color = colors.onBackground)
                Spacer(Modifier.height(spacing.md))
            }
            Spacer(Modifier.height(spacing.lg))
            Surface(
                onClick = onAction,
                enabled = actionEnabled,
                shape = CommunisTheme.shapes.small,
                color = if (actionEnabled) colors.primary else colors.surfaceVariant,
                contentColor = if (actionEnabled) colors.onPrimary else colors.outline,
                modifier = Modifier.fillMaxWidth().heightIn(min = CommunisTheme.sizes.touchTarget),
            ) {
                Box(Modifier.padding(spacing.sm), contentAlignment = Alignment.Center) {
                    Text(action, style = CommunisTheme.typography.labelLarge)
                }
            }
            note?.let {
                Spacer(Modifier.height(spacing.sm))
                Text(it, style = CommunisTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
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
