package io.github.akileshd.communis.feature.entry.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.StampRow
import io.github.akileshd.communis.core.designsystem.component.coverFrame
import io.github.akileshd.communis.core.designsystem.component.rememberDayMonthFormatter
import io.github.akileshd.communis.core.designsystem.cover.CoverTitle
import io.github.akileshd.communis.core.designsystem.cover.EntryCover
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.details.Experience
import io.github.akileshd.communis.domain.details.MomentTime

/**
 * The entry view's Details block (DESIGN.md → Entry view → Details, #166–#170): the stamps row
 * (wraps), then one Meta line: First time / Again · Unfinished · Favourite moment 1:12:40 · note.
 * Nothing at all when no mark is set.
 */
@Composable
internal fun DetailsMeta(details: EntryDetails, modifier: Modifier = Modifier) {
    if (!details.hasMarks) return
    val spacing = CommunisTheme.spacing
    val line = detailsLine(details)
    Column(modifier) {
        if (details.stamps.isNotEmpty()) {
            Spacer(Modifier.height(spacing.sm))
            StampRow(details.stamps)
        }
        if (line.isNotEmpty()) {
            Spacer(Modifier.height(spacing.xs))
            Text(line, style = CommunisTheme.type.metaLarge, color = CommunisTheme.palette.muted)
        }
    }
}

@Composable
private fun detailsLine(details: EntryDetails): String {
    val separator = stringResource(R.string.details_separator)
    val parts = buildList {
        details.experience?.let { add(stringResource(if (it == Experience.FIRST) R.string.seen_first else R.string.seen_again)) }
        if (details.unfinished) add(stringResource(R.string.details_unfinished))
        details.moment?.let { m ->
            add(stringResource(R.string.entry_moment, MomentTime.format(m.seconds)))
            m.note?.let(::add)
        }
    }
    return parts.joinToString(separator)
}

/**
 * The thread (#167): "Thread · 4 entries", then 40×56 covers 12 dp apart that scroll sideways, the
 * day and month under each. The current entry has the Marigold tick and isn't tappable.
 */
@Composable
internal fun ThreadStrip(items: List<ThreadItemUi>, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    if (items.size < 2) return
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    Column(modifier) {
        Text(
            pluralStringResource(R.plurals.thread_count, items.size, items.size).uppercase(),
            style = CommunisTheme.type.sectionLabel,
            color = palette.muted,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(spacing.sm))
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            items.forEach { item -> ThreadCover(item, onOpen) }
        }
    }
}

@Composable
private fun ThreadCover(item: ThreadItemUi, onOpen: (String) -> Unit) {
    val sizes = CommunisTheme.sizes
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    val title = item.title ?: stringResource(R.string.entry_untitled)
    val date = rememberDayMonthFormatter().format(item.experiencedOn)
    val label = if (item.isCurrent) stringResource(R.string.thread_current, title) else "$title, $date"
    val tap = if (item.isCurrent) Modifier else Modifier.clickable(role = Role.Button) { onOpen(item.id) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(min = sizes.touchTarget)
            .then(tap)
            .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        EntryCover(
            cover = item.cover,
            titleSize = CoverTitle.Initial,
            modifier = Modifier
                .size(sizes.threadThumbWidth, sizes.threadThumbHeight)
                .coverFrame(CommunisTheme.shapeTokens.coverSmall),
        )
        Spacer(Modifier.height(spacing.xxs))
        Text(date, style = CommunisTheme.type.meta, color = if (item.isCurrent) palette.ink else palette.faint, maxLines = 1)
        Spacer(Modifier.height(spacing.xxs))
        Box(
            Modifier
                .size(sizes.tabTickWidth, sizes.tabTickHeight)
                .background(if (item.isCurrent) palette.accent else palette.background),
        )
        Spacer(Modifier.padding(bottom = spacing.xxs))
    }
}
