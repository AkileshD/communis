package io.github.akileshd.communis.feature.profile.ui

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.PlaceholderScreen
import io.github.akileshd.communis.core.designsystem.component.SectionLabel

/** Shell: Profile tab with Settings inside it (DECISIONS.md #57). Contents are open (#3). */
@Composable
fun ProfileScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = stringResource(R.string.screen_profile),
        note = stringResource(R.string.profile_settings_empty),
        noteLabel = { SectionLabel(stringResource(R.string.profile_settings)) },
        modifier = modifier.statusBarsPadding(),
    )
}

@Preview(showBackground = true)
@Composable
private fun ProfileScreenPreview() {
    CommunisTheme { ProfileScreen() }
}
