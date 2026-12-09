package io.github.akileshd.communis.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.akileshd.communis.core.designsystem.CommunisTheme

/** Overflow menu in the visual system: Raised surface, hairline chip stroke, 8 dp corners. */
@Composable
fun CommunisMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = CommunisTheme.shapeTokens.chip,
        containerColor = CommunisTheme.palette.raised,
        border = BorderStroke(CommunisTheme.sizes.hairline, CommunisTheme.palette.chipStroke),
        content = content,
    )
}

/** Menu row; [destructive] uses the error role for icon and text. */
@Composable
fun CommunisMenuItem(icon: ImageVector, label: String, onClick: () -> Unit, destructive: Boolean = false) {
    val palette = CommunisTheme.palette
    DropdownMenuItem(
        text = { Text(label, style = CommunisTheme.typography.bodyLarge) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(CommunisTheme.sizes.icon)) },
        colors = MenuDefaults.itemColors(
            textColor = if (destructive) palette.error else palette.ink,
            leadingIconColor = if (destructive) palette.error else palette.muted,
        ),
        onClick = onClick,
    )
}
