package io.github.akileshd.communis.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme

/**
 * Phase 0 stand-in for a screen: a left-aligned serif title and a quiet note. Replaced screen by
 * screen as each phase lands. [onBack] shows a back affordance; [trailing] holds header actions.
 */
@Composable
fun PlaceholderScreen(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = CommunisTheme.spacing.lg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(CommunisTheme.sizes.touchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = stringResource(R.string.nav_back),
                        modifier = Modifier.size(CommunisTheme.sizes.icon),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            trailing()
        }
        Spacer(Modifier.height(CommunisTheme.spacing.xl))
        Text(
            text = title,
            style = CommunisTheme.typography.displaySmall,
            color = CommunisTheme.colors.onBackground,
        )
        Spacer(Modifier.height(CommunisTheme.spacing.sm))
        Text(
            text = stringResource(R.string.screen_placeholder),
            style = CommunisTheme.typography.bodyMedium,
            color = CommunisTheme.colors.onSurfaceVariant,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PlaceholderScreenPreview() {
    CommunisTheme {
        PlaceholderScreen(title = "Home", onBack = {})
    }
}
