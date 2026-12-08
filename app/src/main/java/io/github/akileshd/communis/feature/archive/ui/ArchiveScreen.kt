package io.github.akileshd.communis.feature.archive.ui

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.PlaceholderScreen

/** Shell until Phase 3 adds Pinned, Folders and On this day (DECISIONS.md #59, #67). */
@Composable
fun ArchiveScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = stringResource(R.string.screen_archive),
        note = stringResource(R.string.archive_coming),
        modifier = modifier.statusBarsPadding(),
    )
}

@Preview(showBackground = true)
@Composable
private fun ArchiveScreenPreview() {
    CommunisTheme { ArchiveScreen() }
}
