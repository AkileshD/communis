package io.github.akileshd.communis.feature.entry.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.PlaceholderScreen

/** Phase 0 placeholder. Real content arrives in its phase (PLAN.md roadmap). */
@Composable
fun EntryScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PlaceholderScreen(title = stringResource(R.string.screen_entry), modifier = modifier, onBack = onBack)
}

@Preview(showBackground = true)
@Composable
private fun EntryScreenPreview() {
    CommunisTheme {
        EntryScreen(onBack = {})
    }
}
