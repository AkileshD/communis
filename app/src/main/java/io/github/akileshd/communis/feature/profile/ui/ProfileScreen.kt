package io.github.akileshd.communis.feature.profile.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.PlaceholderScreen

/** Phase 0 placeholder. Real content arrives in its phase (PLAN.md roadmap). */
@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PlaceholderScreen(title = stringResource(R.string.screen_profile), modifier = modifier, onBack = onBack)
}

@Preview(showBackground = true)
@Composable
private fun ProfileScreenPreview() {
    CommunisTheme {
        ProfileScreen(onBack = {})
    }
}
