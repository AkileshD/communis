package io.github.akileshd.communis.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme

/** Top-level tabs shown in the bottom bar. */
enum class BottomTab { Home, Search, Archive, Profile }

/**
 * Light bottom bar (DESIGN.md: minimal chrome, DECISIONS.md #57): Home · Search · (+) · Archive ·
 * Profile. Tabs are quiet line icons; the centre (+) is the one strong element.
 */
@Composable
fun CommunisBottomBar(
    selected: BottomTab,
    onSelect: (BottomTab) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CommunisTheme.colors.background,
        tonalElevation = CommunisTheme.elevation.none,
    ) {
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .height(CommunisTheme.sizes.bottomBarHeight)
                .padding(horizontal = CommunisTheme.spacing.md)
                .selectableGroup(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TabButton(
                iconRes = R.drawable.ic_home,
                label = stringResource(R.string.nav_home),
                isSelected = selected == BottomTab.Home,
                onClick = { onSelect(BottomTab.Home) },
            )
            TabButton(
                iconRes = R.drawable.ic_search,
                label = stringResource(R.string.nav_search),
                isSelected = selected == BottomTab.Search,
                onClick = { onSelect(BottomTab.Search) },
            )
            Box(contentAlignment = Alignment.Center) {
                Surface(
                    onClick = onCreate,
                    shape = CommunisTheme.shapes.large,
                    color = CommunisTheme.colors.primary,
                    contentColor = CommunisTheme.colors.onPrimary,
                    modifier = Modifier
                        .size(CommunisTheme.sizes.createButton)
                        .semantics { role = Role.Button },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = stringResource(R.string.nav_new_entry),
                            modifier = Modifier.size(CommunisTheme.sizes.icon),
                        )
                    }
                }
            }
            TabButton(
                iconRes = R.drawable.ic_archive,
                label = stringResource(R.string.nav_archive),
                isSelected = selected == BottomTab.Archive,
                onClick = { onSelect(BottomTab.Archive) },
            )
            TabButton(
                iconRes = R.drawable.ic_profile,
                label = stringResource(R.string.nav_profile),
                isSelected = selected == BottomTab.Profile,
                onClick = { onSelect(BottomTab.Profile) },
            )
        }
    }
}

@Composable
private fun TabButton(
    iconRes: Int,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = if (isSelected) {
                CommunisTheme.colors.onBackground
            } else {
                CommunisTheme.colors.outline
            },
        ),
        modifier = Modifier
            .size(CommunisTheme.sizes.touchTarget)
            .semantics {
                selected = isSelected
                role = Role.Tab
            },
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = label,
            modifier = Modifier.size(CommunisTheme.sizes.icon),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CommunisBottomBarPreview() {
    CommunisTheme {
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
