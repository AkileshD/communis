package io.github.akileshd.communis.feature.search.ui

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.PlaceholderScreen

/** Phase 0 placeholder. Real content arrives in its phase (PLAN.md roadmap). */
@Composable
fun SearchScreen(
    modifier: Modifier = Modifier,
) {
    PlaceholderScreen(title = stringResource(R.string.screen_search), modifier = modifier.statusBarsPadding())
}

@Preview(showBackground = true)
@Composable
private fun SearchScreenPreview() {
    CommunisTheme {
        SearchScreen()
    }
}
