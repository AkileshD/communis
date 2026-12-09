package io.github.akileshd.communis.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons

/** Top-level tabs shown in the bottom bar. */
enum class BottomTab { Home, Search, Archive, Profile }

/**
 * Bottom bar (DESIGN.md → Visual system → Bottom bar, DECISIONS.md #57): Home · Search · (+) ·
 * Archive · Profile on Night with a hairline on top and no labels. The active tab is Ink with a
 * small Marigold tick under it (no pill, no ripple blob); the Marigold (+) is the one strong element.
 */
@Composable
fun CommunisBottomBar(
    selected: BottomTab,
    onSelect: (BottomTab) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CommunisTheme.palette
    Column(modifier.fillMaxWidth().background(palette.background)) {
        HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = palette.hairline)
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .fillMaxWidth()
                .height(CommunisTheme.sizes.bottomBarHeight)
                .padding(horizontal = CommunisTheme.spacing.xs)
                .selectableGroup(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TabButton(CommunisIcons.Home, stringResource(R.string.nav_home), selected == BottomTab.Home) { onSelect(BottomTab.Home) }
            TabButton(CommunisIcons.Search, stringResource(R.string.nav_search), selected == BottomTab.Search) { onSelect(BottomTab.Search) }
            CreateButton(onCreate)
            TabButton(CommunisIcons.Archive, stringResource(R.string.nav_archive), selected == BottomTab.Archive) { onSelect(BottomTab.Archive) }
            TabButton(CommunisIcons.Profile, stringResource(R.string.nav_profile), selected == BottomTab.Profile) { onSelect(BottomTab.Profile) }
        }
    }
}

@Composable
private fun CreateButton(onCreate: () -> Unit) {
    val sizes = CommunisTheme.sizes
    val label = stringResource(R.string.nav_new_entry)
    // 48 dp target around the 56×40 dp Marigold block.
    Box(
        modifier = Modifier
            .size(sizes.createButtonWidth, sizes.touchTarget)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onCreate)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(sizes.createButtonWidth, sizes.createButtonHeight)
                .clip(CommunisTheme.shapeTokens.createButton)
                .background(CommunisTheme.palette.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = CommunisIcons.PlusBold,
                contentDescription = null,
                tint = CommunisTheme.palette.onAccent,
                modifier = Modifier.size(sizes.icon),
            )
        }
    }
}

@Composable
private fun TabButton(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val palette = CommunisTheme.palette
    val sizes = CommunisTheme.sizes
    Box(
        modifier = Modifier
            .size(sizes.touchTarget)
            .selectable(
                selected = isSelected,
                onClick = onClick,
                role = Role.Tab,
                // No ripple blob (DESIGN.md): the tick is the feedback.
                interactionSource = null,
                indication = null,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isSelected) palette.ink else palette.faint,
            modifier = Modifier.size(sizes.icon),
        )
        if (isSelected) {
            // 12×2 dp tick, its top edge 5 dp below the icon.
            Box(
                Modifier
                    .align(Alignment.Center)
                    .offset(y = sizes.icon / 2 + sizes.tabTickGap + sizes.tabTickHeight / 2)
                    .size(sizes.tabTickWidth, sizes.tabTickHeight)
                    .background(palette.accent),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CommunisBottomBarPreview() {
    CommunisTheme(darkTheme = false) {
        CommunisBottomBar(selected = BottomTab.Home, onSelect = {}, onCreate = {})
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CommunisBottomBarDarkPreview() {
    CommunisTheme(darkTheme = true) {
        CommunisBottomBar(selected = BottomTab.Search, onSelect = {}, onCreate = {})
    }
}
