package io.github.akileshd.communis.feature.archive.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons

/** Archive → Looking back: a row in the folder-row style that opens a screen (DECISIONS.md #156). */
@Composable
internal fun LookingBackRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    val palette = CommunisTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = CommunisTheme.sizes.folderRowHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = CommunisTheme.spacing.gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = palette.muted, modifier = Modifier.size(CommunisTheme.sizes.folderIcon))
        Spacer(Modifier.width(CommunisTheme.spacing.md))
        Text(title, style = CommunisTheme.typography.titleMedium, color = palette.ink, modifier = Modifier.weight(1f))
        Icon(CommunisIcons.Arrow, contentDescription = null, tint = palette.faint, modifier = Modifier.size(CommunisTheme.sizes.icon))
    }
}

/** The back row the sub-screens share with See all and folders. */
@Composable
internal fun BackRow(onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = CommunisTheme.sizes.touchTarget), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(CommunisIcons.Back, contentDescription = stringResource(R.string.nav_back), modifier = Modifier.size(CommunisTheme.sizes.icon))
        }
    }
}
