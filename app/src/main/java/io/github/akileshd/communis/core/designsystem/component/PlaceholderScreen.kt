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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons

/**
 * Stand-in for a screen whose phase hasn't landed yet: a left-aligned serif title and a quiet note. Replaced screen by
 * screen as each phase lands. [onBack] shows a back affordance; [trailing] holds header actions.
 */
@Composable
fun PlaceholderScreen(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    note: String = stringResource(R.string.screen_placeholder),
    noteLabel: (@Composable () -> Unit)? = null,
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
                        imageVector = CommunisIcons.Back,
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
        Spacer(Modifier.height(if (noteLabel != null) CommunisTheme.spacing.xl else CommunisTheme.spacing.sm))
        noteLabel?.let {
            it()
            Spacer(Modifier.height(CommunisTheme.spacing.xs))
        }
        Text(
            text = note,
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
