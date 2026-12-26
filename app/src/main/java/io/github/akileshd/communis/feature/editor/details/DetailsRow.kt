package io.github.akileshd.communis.feature.editor.details

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.StampChip
import io.github.akileshd.communis.core.designsystem.component.coverFrame
import io.github.akileshd.communis.core.designsystem.cover.CoverPalettes
import io.github.akileshd.communis.core.designsystem.cover.CoverTitle
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.core.designsystem.cover.EntryCover
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.domain.details.DetailsSummary
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.details.Experience
import io.github.akileshd.communis.domain.details.FavouriteMoment
import io.github.akileshd.communis.domain.details.FixedStamp
import io.github.akileshd.communis.domain.details.Stamp
import io.github.akileshd.communis.domain.details.Stamps

/** What the Details row can ask the editor to do. */
data class DetailsActions(
    val toggleExpanded: () -> Unit = {},
    val diaryChange: (String?) -> Unit = {},
    val toggleStamp: (Stamp) -> Unit = {},
    val ownWordChange: (String) -> Unit = {},
    val addOwnWord: () -> Unit = {},
    val addSuggestion: (String) -> Unit = {},
    val experienceChange: (Experience?) -> Unit = {},
    val unfinishedChange: (Boolean) -> Unit = {},
    val momentTimeChange: (String) -> Unit = {},
    val momentNoteChange: (String) -> Unit = {},
    val openLinkSheet: () -> Unit = {},
    val unlink: () -> Unit = {},
    val comfortPileChange: (Boolean) -> Unit = {},
    val linkQueryChange: (String) -> Unit = {},
    val linkTo: (String) -> Unit = {},
    val closeLinkSheet: () -> Unit = {},
)

/** The summary's words from the app's strings (#172). */
@Composable
fun rememberSummaryWords(separator: String = stringResource(R.string.details_separator)): DetailsSummary.Words {
    // Plurals need the count, so each count up to the limit is resolved here.
    val counts = (1..Stamps.MAX_PER_ENTRY).map { pluralStringResource(R.plurals.details_stamp_count, it, it) }
    val first = stringResource(R.string.seen_first)
    val again = stringResource(R.string.seen_again)
    val unfinished = stringResource(R.string.details_unfinished)
    val linked = stringResource(R.string.details_linked)
    val comfort = stringResource(R.string.details_comfort)
    return remember(separator, counts, first, again, unfinished, linked, comfort) {
        object : DetailsSummary.Words {
            override fun stamps(count: Int): String = counts.getOrNull(count - 1) ?: count.toString()
            override fun experience(experience: Experience): String = if (experience == Experience.FIRST) first else again
            override val unfinished: String = unfinished
            override val linked: String = linked
            override val comfortPile: String = comfort
            override val separator: String = separator
        }
    }
}

/**
 * The editor's Details row (DESIGN.md → Details row, #172): one 48 dp line with the summary,
 * expanding in place to Stamps · First time / again · Unfinished · Favourite moment · Linked
 * entry · In Comfort pile.
 */
@Composable
fun DetailsRow(state: DetailsUi, actions: DetailsActions, modifier: Modifier = Modifier) {
    val palette = CommunisTheme.palette
    val sizes = CommunisTheme.sizes
    val spacing = CommunisTheme.spacing
    val summary = DetailsSummary.text(state.summary, rememberSummaryWords())
    val spoken = DetailsSummary.text(state.summary, rememberSummaryWords(", "))
    val title = stringResource(R.string.details_title)
    val stateText = stringResource(if (state.expanded) R.string.details_expanded else R.string.details_collapsed)
    Column(modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = sizes.touchTarget)
                .toggleable(value = state.expanded, role = Role.Button, onValueChange = { actions.toggleExpanded() })
                .semantics(mergeDescendants = true) {
                    contentDescription = listOf(title, spoken).filter { it.isNotEmpty() }.joinToString(", ")
                    stateDescription = stateText
                },
        ) {
            Icon(CommunisIcons.Details, contentDescription = null, tint = palette.muted, modifier = Modifier.size(sizes.icon))
            Spacer(Modifier.width(spacing.xs))
            Text(title, style = CommunisTheme.type.cardTitle, color = palette.ink)
            if (summary.isNotEmpty()) {
                Text(
                    " $summary",
                    style = CommunisTheme.type.meta,
                    color = palette.faint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
        if (state.expanded) {
            Column(
                verticalArrangement = Arrangement.spacedBy(spacing.md),
                modifier = Modifier.padding(top = spacing.xs, bottom = spacing.xs),
            ) {
                DiarySection(state, actions.diaryChange)
                StampsSection(state, actions)
                SeenSection(state.details.experience, actions.experienceChange)
                SwitchRow(stringResource(R.string.details_unfinished), stringResource(R.string.details_unfinished_hint), null, state.details.unfinished, actions.unfinishedChange)
                MomentSection(state, actions)
                LinkSection(state.linked, state.canLink, actions)
                SwitchRow(stringResource(R.string.details_comfort), null, CommunisIcons.Comfort, state.inComfortPile, actions.comfortPileChange)
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = CommunisTheme.type.sectionLabel,
        color = CommunisTheme.palette.muted,
        modifier = Modifier
            .padding(bottom = CommunisTheme.spacing.xs)
            .semantics { heading() },
    )
}

@Composable
private fun StampsSection(state: DetailsUi, actions: DetailsActions) {
    val spacing = CommunisTheme.spacing
    val selectedText = stringResource(R.string.stamp_selected)
    val notSelectedText = stringResource(R.string.stamp_not_selected)
    val removeText = stringResource(R.string.stamp_remove)
    Column {
        SectionLabel(stringResource(R.string.details_stamps))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xxs),
        ) {
            FixedStamp.entries.forEach { fixed ->
                val stamp = Stamp.Fixed(fixed)
                val selected = stamp in state.details.stamps
                StampChip(stamp, selected = selected, state = if (selected) selectedText else notSelectedText) { actions.toggleStamp(stamp) }
            }
            // The user's own words on this entry follow; a tap removes one.
            state.details.stamps.filterIsInstance<Stamp.Custom>().forEach { own ->
                StampChip(own, selected = true, state = selectedText, onClickLabel = removeText) { actions.toggleStamp(own) }
            }
        }
        if (state.stampsFull) {
            Text(
                stringResource(R.string.stamp_full),
                style = CommunisTheme.type.metaLarge,
                color = CommunisTheme.palette.muted,
                modifier = Modifier
                    .padding(top = spacing.xxs)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Spacer(Modifier.height(spacing.xs))
        DetailsField(
            value = state.ownWord,
            hint = stringResource(R.string.stamp_own_hint),
            onValueChange = actions.ownWordChange,
            imeAction = ImeAction.Done,
            onIme = actions.addOwnWord,
            capitalization = KeyboardCapitalization.None,
        )
        if (state.suggestions.isNotEmpty()) {
            Spacer(Modifier.height(spacing.xs))
            Text(stringResource(R.string.stamp_suggested), style = CommunisTheme.type.meta, color = CommunisTheme.palette.faint)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xxs),
            ) {
                state.suggestions.forEach { word ->
                    StampChip(Stamp.Custom(word), state = notSelectedText) { actions.addSuggestion(word) }
                }
            }
        }
    }
}

/** Diary (#233): Others (no diary, #245) · each visible diary, single choice, in the chip style; first in Details. */
@Composable
private fun DiarySection(state: DetailsUi, onChange: (String?) -> Unit) {
    val spacing = CommunisTheme.spacing
    Column {
        SectionLabel(stringResource(R.string.diary_section))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xxs),
        ) {
            SegmentChip(stringResource(R.string.diary_others), state.details.diaryId == null) { onChange(null) }
            state.diaryChoices.forEach { d ->
                val label = if (d.hidden) stringResource(R.string.diary_hidden_name, d.name) else d.name
                SegmentChip(label, state.details.diaryId == d.id) { onChange(d.id) }
            }
        }
    }
}

/** First time / again (#169): Not set · First time · Again, in the chip style. */
@Composable
private fun SeenSection(experience: Experience?, onChange: (Experience?) -> Unit) {
    val spacing = CommunisTheme.spacing
    Column {
        SectionLabel(stringResource(R.string.details_seen))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xxs),
        ) {
            SegmentChip(stringResource(R.string.seen_not_set), experience == null) { onChange(null) }
            SegmentChip(stringResource(R.string.seen_first), experience == Experience.FIRST) { onChange(Experience.FIRST) }
            SegmentChip(stringResource(R.string.seen_again), experience == Experience.AGAIN) { onChange(Experience.AGAIN) }
        }
    }
}

@Composable
private fun SegmentChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = CommunisTheme.palette
    val sizes = CommunisTheme.sizes
    val content = if (selected) palette.accentText else palette.muted
    Surface(
        shape = CommunisTheme.shapeTokens.chip,
        color = if (selected) palette.background else palette.raised,
        contentColor = content,
        border = BorderStroke(sizes.hairline, if (selected) palette.accentText else palette.chipStroke),
        modifier = Modifier
            .heightIn(min = sizes.touchTarget)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Box(Modifier.padding(horizontal = CommunisTheme.spacing.sm), contentAlignment = Alignment.Center) {
            Text(label, style = CommunisTheme.type.action)
        }
    }
}

/** A switch row; the theme's switch restyled: Marigold track when on, Chip stroke when off. */
@Composable
private fun SwitchRow(title: String, hint: String?, icon: ImageVector?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = CommunisTheme.palette
    val spacing = CommunisTheme.spacing
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = CommunisTheme.sizes.touchTarget)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    ) {
        icon?.let {
            Icon(it, contentDescription = null, tint = palette.muted, modifier = Modifier.size(CommunisTheme.sizes.icon))
            Spacer(Modifier.width(spacing.xs))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = CommunisTheme.type.chipTitle, color = palette.ink)
            hint?.let { Text(it, style = CommunisTheme.type.meta, color = palette.faint) }
        }
        Spacer(Modifier.width(spacing.md))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent,
                checkedBorderColor = palette.accent,
                uncheckedThumbColor = palette.faint,
                uncheckedTrackColor = palette.raised,
                uncheckedBorderColor = palette.chipStroke,
            ),
        )
    }
}

/** Favourite moment (#168): the time with the parser's error under it, then the note. */
@Composable
private fun MomentSection(state: DetailsUi, actions: DetailsActions) {
    val spacing = CommunisTheme.spacing
    var timeFocused by remember { mutableStateOf(false) }
    Column {
        SectionLabel(stringResource(R.string.details_moment))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(CommunisIcons.Moment, contentDescription = null, tint = CommunisTheme.palette.muted, modifier = Modifier.size(CommunisTheme.sizes.icon))
            Spacer(Modifier.width(spacing.xs))
            DetailsField(
                value = state.momentText,
                hint = stringResource(R.string.moment_hint),
                label = stringResource(R.string.details_moment),
                onValueChange = actions.momentTimeChange,
                imeAction = ImeAction.Next,
                capitalization = KeyboardCapitalization.None,
                isError = state.momentErrorVisible(timeFocused),
                modifier = Modifier.onFocusChanged { timeFocused = it.isFocused },
            )
        }
        if (state.momentErrorVisible(timeFocused)) {
            Text(
                stringResource(R.string.moment_invalid),
                style = CommunisTheme.type.metaLarge,
                color = CommunisTheme.palette.error,
                modifier = Modifier
                    .padding(top = spacing.xxs)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Spacer(Modifier.height(spacing.xs))
        DetailsField(
            value = state.momentNote,
            hint = stringResource(R.string.moment_note_hint),
            onValueChange = actions.momentNoteChange,
            imeAction = ImeAction.Done,
            enabled = state.canNote,
        )
    }
}

/** Linked entry (#167): the entry and its thread size with Unlink, or "Link to an entry". */
@Composable
private fun LinkSection(linked: LinkedEntryUi?, canLink: Boolean, actions: DetailsActions) {
    val palette = CommunisTheme.palette
    val sizes = CommunisTheme.sizes
    val spacing = CommunisTheme.spacing
    Column {
        SectionLabel(stringResource(R.string.details_link))
        if (linked != null) {
            val title = linked.title ?: stringResource(R.string.entry_untitled)
            val count = pluralStringResource(R.plurals.thread_count, linked.threadSize, linked.threadSize)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .semantics(mergeDescendants = true) {},
                ) {
                    EntryCover(
                        cover = linked.cover,
                        titleSize = CoverTitle.Initial,
                        modifier = Modifier
                            .size(sizes.thumbWidth, sizes.thumbHeight)
                            .coverFrame(CommunisTheme.shapeTokens.coverSmall),
                    )
                    Spacer(Modifier.width(spacing.sm))
                    Column(Modifier.weight(1f)) {
                        Text(title, style = CommunisTheme.type.cardTitle, color = palette.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(count, style = CommunisTheme.type.meta, color = palette.faint)
                    }
                }
                TextButton(onClick = actions.unlink, modifier = Modifier.heightIn(min = sizes.touchTarget)) {
                    Text(stringResource(R.string.link_unlink), style = CommunisTheme.type.action, color = palette.accentText)
                }
            }
        }
        // A saved entry already in a thread can link again: the two threads merge (#167).
        if (canLink) {
            TextButton(onClick = actions.openLinkSheet, modifier = Modifier.heightIn(min = sizes.touchTarget)) {
                Icon(CommunisIcons.Link, contentDescription = null, tint = palette.accentText, modifier = Modifier.size(sizes.icon))
                Spacer(Modifier.width(spacing.xs))
                Text(stringResource(R.string.link_to_entry), style = CommunisTheme.type.link, color = palette.accentText)
            }
        }
    }
}

/** A one-line field in the Search field's style (Raised, Chip stroke). */
@Composable
internal fun DetailsField(
    value: String,
    hint: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = hint,
    imeAction: ImeAction = ImeAction.Done,
    onIme: () -> Unit = {},
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    isError: Boolean = false,
    enabled: Boolean = true,
    leading: ImageVector? = null,
) {
    val palette = CommunisTheme.palette
    val sizes = CommunisTheme.sizes
    val spacing = CommunisTheme.spacing
    Surface(
        shape = CommunisTheme.shapeTokens.chip,
        color = palette.raised,
        contentColor = palette.ink,
        border = BorderStroke(sizes.hairline, if (isError) palette.error else palette.chipStroke),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.touchTarget),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            leading?.let {
                Icon(it, contentDescription = null, tint = palette.faint, modifier = Modifier.padding(start = spacing.sm).size(sizes.icon))
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                textStyle = CommunisTheme.typography.bodyLarge.copy(color = if (enabled) palette.ink else palette.faint),
                cursorBrush = SolidColor(palette.accentText),
                keyboardOptions = KeyboardOptions(capitalization = capitalization, imeAction = imeAction),
                keyboardActions = KeyboardActions(onDone = { onIme() }, onSearch = { onIme() }),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = spacing.sm, vertical = spacing.xs)
                    .semantics { contentDescription = label },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            Text(hint, style = CommunisTheme.typography.bodyLarge, color = palette.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        inner()
                    }
                },
            )
        }
    }
}

// --- Previews (realistic data, light and dark) ---------------------------------------------------

internal fun previewFrieren(expanded: Boolean = true) = DetailsUi(
    expanded = expanded,
    details = EntryDetails(
        stamps = listOf(Stamp.Fixed(FixedStamp.STAYED), Stamp.Custom("the bell")),
        experience = Experience.AGAIN,
        moment = FavouriteMoment(4360, "Himmel's statue"),
        diaryId = "a",
    ),
    diaries = listOf(DiaryChoiceUi("a", "Anime & Manga"), DiaryChoiceUi("m", "Movies"), DiaryChoiceUi("t", "TV"), DiaryChoiceUi("b", "Books", hidden = true)),
    momentText = "1:12:40",
    momentNote = "Himmel's statue",
    suggestions = listOf("cozy", "rain on glass"),
    linked = LinkedEntryUi("e9", "Frieren, episode 9", CoverUi.Default(CoverPalettes.forEntry("sea", "e9"), "Frieren, episode 9"), 3),
)

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun DetailsRowPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) {
            DetailsRow(previewFrieren(), DetailsActions(), Modifier.padding(CommunisTheme.spacing.lg))
        }
    }
}

@Preview(showBackground = true, heightDp = 1100, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetailsRowDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) {
            DetailsRow(
                DetailsUi(expanded = true, details = EntryDetails(unfinished = true), inComfortPile = true, momentText = "1:72", stampsFull = true),
                DetailsActions(),
                Modifier.padding(CommunisTheme.spacing.lg),
            )
        }
    }
}

@Preview(showBackground = true, fontScale = 2f, heightDp = 1600)
@Composable
private fun DetailsRowLargeFontPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) {
            DetailsRow(previewFrieren(), DetailsActions(), Modifier.padding(CommunisTheme.spacing.lg))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DetailsRowCollapsedPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) {
            DetailsRow(previewFrieren(expanded = false), DetailsActions(), Modifier.padding(CommunisTheme.spacing.lg))
        }
    }
}
