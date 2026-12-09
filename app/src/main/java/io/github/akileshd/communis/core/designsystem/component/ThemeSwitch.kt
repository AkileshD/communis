package io.github.akileshd.communis.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.motion.pressScale

/** Light/dark switch handed down from the activity, which owns the theme. */
@Immutable
data class ThemeSwitchState(val isDark: Boolean, val toggle: () -> Unit)

val LocalThemeSwitch = staticCompositionLocalOf { ThemeSwitchState(isDark = true, toggle = {}) }

/**
 * Home header switch (DECISIONS.md #103): the 40 dp Raised circle with a chip stroke that the
 * avatar used, inside a 48 dp target. Shows the theme a tap switches to (sun in dark, moon in light).
 */
@Composable
fun ThemeSwitchButton(modifier: Modifier = Modifier) {
    val state = LocalThemeSwitch.current
    val sizes = CommunisTheme.sizes
    val label = stringResource(if (state.isDark) R.string.theme_switch_to_light else R.string.theme_switch_to_dark)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(sizes.touchTarget)
            .pressScale(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = label, onClick = state.toggle)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = CommunisTheme.palette.raised,
            contentColor = CommunisTheme.palette.muted,
            border = BorderStroke(sizes.hairline, CommunisTheme.palette.chipStroke),
            modifier = Modifier.size(sizes.avatar),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (state.isDark) CommunisIcons.Sun else CommunisIcons.Moon,
                    contentDescription = null,
                    modifier = Modifier.size(sizes.icon - CommunisTheme.spacing.xxs),
                )
            }
        }
    }
}

@Preview
@Composable
private fun ThemeSwitchDarkPreview() {
    CommunisTheme(darkTheme = true) { ThemeSwitchButton() }
}

@Preview
@Composable
private fun ThemeSwitchLightPreview() {
    CommunisTheme(darkTheme = false) { ThemeSwitchButton() }
}
