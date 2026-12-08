package io.github.akileshd.communis.feature.home.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.PlaceholderScreen
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.painterResource

/** Phase 0 placeholder. Real content arrives in its phase (PLAN.md roadmap). */
@Composable
fun HomeScreen(
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PlaceholderScreen(
        title = stringResource(R.string.screen_home),
        modifier = modifier,
        trailing = {
            IconButton(onClick = onOpenProfile) {
                Icon(
                    painter = painterResource(R.drawable.ic_profile),
                    contentDescription = stringResource(R.string.nav_profile),
                    modifier = Modifier.size(CommunisTheme.sizes.icon),
                )
            }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    CommunisTheme {
        HomeScreen(onOpenProfile = {})
    }
}
