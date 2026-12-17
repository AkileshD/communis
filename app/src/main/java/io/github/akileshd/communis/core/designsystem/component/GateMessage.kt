package io.github.akileshd.communis.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme

/**
 * The layout of the screens that stand in front of the app (key loss, couldn't open, the lock):
 * an optional wide logo, a title in the display style, paragraphs, one Marigold action and a note.
 */
@Composable
fun GateMessage(
    title: String,
    paragraphs: List<String>,
    action: String?,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    actionEnabled: Boolean = true,
    note: String? = null,
    showLogo: Boolean = false,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
) {
    val spacing = CommunisTheme.spacing
    val colors = CommunisTheme.colors
    val sizes = CommunisTheme.sizes
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = spacing.lg, vertical = spacing.xxl),
        horizontalAlignment = Alignment.Start,
    ) {
        Column(Modifier.widthIn(max = sizes.readingColumnMax)) {
            if (showLogo) {
                Image(
                    painter = painterResource(R.drawable.communis_logo),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    modifier = Modifier.heightIn(max = minOf(sizes.logoMaxHeight, sizes.headerHeight - spacing.md)),
                )
                Spacer(Modifier.height(spacing.xl))
            }
            Text(title, style = CommunisTheme.typography.displaySmall, color = colors.onBackground, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(spacing.lg))
            paragraphs.forEach {
                Text(it, style = CommunisTheme.typography.bodyLarge, color = colors.onBackground)
                Spacer(Modifier.height(spacing.md))
            }
            if (action != null) {
                Spacer(Modifier.height(spacing.lg))
                PrimaryButton(action, onAction, enabled = actionEnabled)
            }
            if (secondary != null) {
                Spacer(Modifier.height(spacing.xs))
                androidx.compose.material3.TextButton(onClick = onSecondary, modifier = Modifier.fillMaxWidth().heightIn(min = sizes.touchTarget)) {
                    Text(secondary, style = CommunisTheme.typography.labelLarge, color = CommunisTheme.palette.muted)
                }
            }
            note?.let {
                Spacer(Modifier.height(spacing.sm))
                Text(it, style = CommunisTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

/** The one Marigold action of a page (gate screens, Back up, Restore): full width of the column. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = CommunisTheme.colors
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CommunisTheme.shapes.small,
        color = if (enabled) colors.primary else colors.surfaceVariant,
        contentColor = if (enabled) colors.onPrimary else colors.outline,
        modifier = modifier.fillMaxWidth().heightIn(min = CommunisTheme.sizes.touchTarget),
    ) {
        Box(Modifier.padding(CommunisTheme.spacing.sm), contentAlignment = Alignment.Center) {
            Text(text, style = CommunisTheme.typography.labelLarge)
        }
    }
}
