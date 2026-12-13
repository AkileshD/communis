package io.github.akileshd.communis.feature.editor.details

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.coverFrame
import io.github.akileshd.communis.core.designsystem.component.rememberShortDateFormatter
import io.github.akileshd.communis.core.designsystem.cover.CoverPalettes
import io.github.akileshd.communis.core.designsystem.cover.CoverTitle
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.core.designsystem.cover.EntryCover
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import java.time.LocalDate

/** "Link to an entry" (DESIGN.md → Link sheet, #167): a sheet on Raised; tap links and closes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkSheet(state: LinkSheetUi, actions: DetailsActions) {
    ModalBottomSheet(
        onDismissRequest = actions.closeLinkSheet,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CommunisTheme.palette.raised,
        contentColor = CommunisTheme.palette.ink,
        shape = CommunisTheme.shapes.extraLarge,
    ) {
        LinkSheetContent(state, actions.linkQueryChange, actions.linkTo)
    }
}

@Composable
internal fun LinkSheetContent(state: LinkSheetUi, onQueryChange: (String) -> Unit, onPick: (String) -> Unit) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    Column(Modifier.navigationBarsPadding()) {
        Text(
            stringResource(R.string.link_sheet_title),
            style = CommunisTheme.typography.headlineSmall,
            modifier = Modifier
                .padding(horizontal = spacing.lg, vertical = spacing.sm)
                .semantics { heading() },
        )
        DetailsField(
            value = state.query,
            hint = stringResource(R.string.link_search_hint),
            onValueChange = onQueryChange,
            imeAction = ImeAction.Search,
            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
            leading = CommunisIcons.Search,
            modifier = Modifier.padding(horizontal = spacing.lg),
        )
        Spacer(Modifier.padding(top = spacing.xs))
        val note = when {
            !state.loaded -> null
            state.rows.isEmpty() && state.showsRecent -> stringResource(R.string.link_empty)
            state.rows.isEmpty() -> stringResource(R.string.link_no_match)
            else -> null
        }
        note?.let {
            Text(
                it,
                style = CommunisTheme.type.metaLarge,
                color = palette.faint,
                modifier = Modifier
                    .padding(horizontal = spacing.lg, vertical = spacing.md)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        LazyColumn(Modifier.padding(bottom = spacing.lg)) {
            if (state.showsRecent && state.rows.isNotEmpty()) {
                item("recent") {
                    Text(
                        stringResource(R.string.link_recent).uppercase(),
                        style = CommunisTheme.type.sectionLabel,
                        color = palette.muted,
                        modifier = Modifier
                            .padding(horizontal = spacing.lg, vertical = spacing.xs)
                            .semantics { heading() },
                    )
                }
            }
            items(state.rows, key = { it.id }) { row -> LinkRow(row) { onPick(row.id) } }
        }
    }
}

@Composable
private fun LinkRow(row: LinkRowUi, onClick: () -> Unit) {
    val palette = CommunisTheme.palette
    val sizes = CommunisTheme.sizes
    val spacing = CommunisTheme.spacing
    val title = row.title ?: stringResource(R.string.entry_untitled)
    val date = rememberShortDateFormatter().format(row.experiencedOn)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = sizes.thumbHeight + spacing.md)
            .padding(horizontal = spacing.lg, vertical = spacing.xs)
            .semantics(mergeDescendants = true) { contentDescription = "$title, $date" },
    ) {
        EntryCover(
            cover = row.cover,
            titleSize = CoverTitle.Initial,
            modifier = Modifier
                .size(sizes.thumbWidth, sizes.thumbHeight)
                .coverFrame(CommunisTheme.shapeTokens.coverSmall),
        )
        Spacer(Modifier.width(spacing.sm))
        Column(Modifier.weight(1f)) {
            Text(title, style = CommunisTheme.type.cardTitle, color = palette.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(date, style = CommunisTheme.type.meta, color = palette.faint, maxLines = 1)
        }
    }
}

// --- Previews ---------------------------------------------------------------------------------

private fun previewRows() = listOf(
    LinkRowUi("e11", "Frieren, episode 11", LocalDate.of(2026, 11, 30), CoverUi.Default(CoverPalettes.forEntry("sea", "e11"), "Frieren, episode 11")),
    LinkRowUi("pd", "Perfect Days", LocalDate.of(2026, 11, 2), CoverUi.Default(CoverPalettes.forEntry("moss", "pd"), "Perfect Days")),
    LinkRowUi("am", "Amélie", LocalDate.of(2026, 10, 12), CoverUi.Default(CoverPalettes.forEntry("rose", "am"), "Amélie")),
)

@Preview(showBackground = true, heightDp = 520)
@Composable
private fun LinkSheetPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.raised) { LinkSheetContent(LinkSheetUi(rows = previewRows(), loaded = true), {}, {}) }
    }
}

@Preview(showBackground = true, heightDp = 520, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LinkSheetDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.raised) { LinkSheetContent(LinkSheetUi(query = "frier", rows = previewRows().take(1), loaded = true), {}, {}) }
    }
}

@Preview(showBackground = true, heightDp = 360, fontScale = 2f)
@Composable
private fun LinkSheetEmptyLargeFontPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.raised) { LinkSheetContent(LinkSheetUi(loaded = true), {}, {}) }
    }
}
