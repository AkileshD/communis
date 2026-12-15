package io.github.akileshd.communis.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.core.designsystem.CommunisTheme

/**
 * The one empty state (DECISIONS.md #213, DESIGN.md → Phase 6): one calm line in Muted, Inter Tight
 * `bodyMedium`, no illustration, no heading, and at most one text action under it. The line is a
 * polite live region, so TalkBack reads it when a list empties (a search with no results).
 */
@Composable
fun EmptyNote(
    text: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
    padding: PaddingValues = PaddingValues(horizontal = CommunisTheme.spacing.gutter, vertical = CommunisTheme.spacing.sm),
) {
    Column(modifier.padding(padding)) {
        Text(
            text = text,
            style = CommunisTheme.typography.bodyMedium,
            color = CommunisTheme.palette.muted,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (action != null) TextAction(action, onAction)
    }
}

/** A quiet text action (link style, accent-as-text) in a 48 dp target; the same look as Archive's section links. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .heightIn(min = CommunisTheme.sizes.touchTarget)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, style = CommunisTheme.type.link, color = CommunisTheme.palette.accentText)
    }
}

@Preview(showBackground = true)
@Composable
private fun EmptyNotePreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) { EmptyNote("Nothing written yet.", action = "Write your first entry") }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EmptyNoteDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) { EmptyNote("Nothing matches.", action = "Clear filters") }
    }
}
