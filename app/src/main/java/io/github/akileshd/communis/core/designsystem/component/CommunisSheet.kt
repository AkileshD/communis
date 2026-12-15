package io.github.akileshd.communis.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.github.akileshd.communis.core.designsystem.CommunisTheme

/**
 * The app's bottom sheet: Raised, no tonal colour, Chip-stroke handle. Its window inherits the
 * activity's FLAG_SECURE (the default `securePolicy` is Inherit, #189).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunisSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CommunisTheme.palette.raised,
        contentColor = CommunisTheme.palette.ink,
        tonalElevation = CommunisTheme.elevation.none,
        shape = CommunisTheme.shapes.extraLarge,
        dragHandle = { BottomSheetDefaults.DragHandle(color = CommunisTheme.palette.chipStroke) },
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = CommunisTheme.spacing.md)) { content() }
    }
}

@Composable
fun SheetTitle(text: String) {
    Text(
        text = text,
        style = CommunisTheme.type.cardTitle,
        color = CommunisTheme.palette.ink,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .padding(horizontal = CommunisTheme.spacing.lg, vertical = CommunisTheme.spacing.sm)
            .semantics { heading() },
    )
}
