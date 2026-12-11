package io.github.akileshd.communis.core.designsystem.component

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.heading
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisColors
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.cover.CoverPalettes
import io.github.akileshd.communis.core.designsystem.cover.CoverTitle
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.core.designsystem.cover.EntryCover
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.motion.LocalCoverOrigin
import io.github.akileshd.communis.core.designsystem.motion.coverKey
import io.github.akileshd.communis.core.designsystem.motion.pressScale
import io.github.akileshd.communis.core.designsystem.motion.sharedCover
import java.time.LocalDate

/** One entry as a card or tile anywhere in the app. */
@Immutable
data class EntryCardUi(
    val id: String,
    /** Display title (title, else first line of the body), or null for "Untitled". */
    val title: String?,
    val experiencedOn: LocalDate,
    val cover: CoverUi,
    /** Words in the stored plain body (DECISIONS.md #84). */
    val wordCount: Int,
)

@Composable
private fun EntryCardUi.label(): String = title ?: stringResource(R.string.entry_untitled)

/** "Tue 8 Dec · 412 words". */
@Composable
fun EntryCardUi.meta(): String = stringResource(
    R.string.meta_separator,
    rememberShortDateFormatter().format(experiencedOn),
    wordCountText(wordCount),
)

/** Cover shape with its 1 dp inner white hairline (9%), so dark covers still have an edge. */
@Composable
internal fun Modifier.coverFrame(shape: Shape, edgeAlpha: Float = COVER_EDGE_ALPHA): Modifier = this
    .clip(shape)
    .border(BorderStroke(CommunisTheme.sizes.hairline, CommunisColors.CoverEdge.copy(alpha = edgeAlpha)), shape)

/**
 * Click that also records which section the cover was tapped in, so the entry hero morphs from
 * this card (DESIGN.md → Motion), with the 0.97 press scale.
 */
@Composable
internal fun Modifier.openEntry(
    entryId: String,
    section: String,
    label: String,
    interaction: MutableInteractionSource,
    onClick: () -> Unit,
): Modifier {
    val origin = LocalCoverOrigin.current
    val actions = LocalEntryActions.current
    val folder = LocalFolderContext.current
    val haptics = LocalHapticFeedback.current
    val moreLabel = stringResource(R.string.action_more_for, label)
    return this
        .pressScale(interaction)
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            role = Role.Button,
            onClickLabel = label,
            onLongClickLabel = moreLabel,
            onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                actions.openMenu(entryId, folder)
            },
        ) {
            origin.section = section
            onClick()
        }
}

/**
 * Home "Recent" card (DECISIONS.md #84, #115): the cover alone (12 dp corners, inner hairline, no
 * shadow), then title and meta below. Default covers also carry their serif title.
 */
@Composable
fun RecentCard(entry: EntryCardUi, section: String, coverWidth: Dp, coverHeight: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = entry.label()
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(coverWidth)
            .openEntry(entry.id, section, label, interaction, onClick)
            .semantics(mergeDescendants = true) {},
    ) {
        EntryCover(
            cover = entry.cover,
            titleSize = CoverTitle.Large,
            modifier = Modifier
                .sharedCover(coverKey(section, entry.id))
                .size(coverWidth, coverHeight)
                .coverFrame(CommunisTheme.shapeTokens.coverLarge),
        )
        Spacer(Modifier.height(CommunisTheme.spacing.xs))
        Text(
            text = label,
            style = CommunisTheme.type.cardTitle,
            color = CommunisTheme.palette.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = entry.meta(),
            style = CommunisTheme.type.meta,
            color = CommunisTheme.palette.faint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Last card of the Recent row: same size as a cover, Raised with a chip stroke. */
@Composable
fun SeeAllCard(count: Int, coverWidth: Dp, coverHeight: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = CommunisTheme.shapeTokens.coverLarge,
        color = CommunisTheme.palette.raised,
        contentColor = CommunisTheme.palette.ink,
        border = BorderStroke(CommunisTheme.sizes.hairline, CommunisTheme.palette.chipStroke),
        interactionSource = interaction,
        modifier = modifier
            .pressScale(interaction)
            .size(coverWidth, coverHeight),
    ) {
        Column(
            modifier = Modifier.padding(CommunisTheme.spacing.md),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Icon(
                imageVector = CommunisIcons.Arrow,
                contentDescription = null,
                tint = CommunisTheme.palette.accentText,
                modifier = Modifier.size(CommunisTheme.sizes.icon),
            )
            Spacer(Modifier.height(CommunisTheme.spacing.sm))
            Text(stringResource(R.string.home_see_all), style = CommunisTheme.type.cardTitle)
            Text(
                text = pluralStringResource(R.plurals.home_entry_count, count, count),
                style = CommunisTheme.type.meta,
                color = CommunisTheme.palette.faint,
            )
        }
    }
}

/** Pinned row chip (DESIGN.md → Cards): Raised, 8 dp corners, chip stroke, small cover, title. */
@Composable
fun PinnedChip(
    entry: EntryCardUi,
    section: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Archive's bigger chip (#104); Home keeps the compact one. */
    large: Boolean = false,
) {
    val label = entry.label()
    val sizes = CommunisTheme.sizes
    val shape = CommunisTheme.shapeTokens.chip
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .heightIn(min = if (large) sizes.pinnedChipLargeHeight else sizes.pinnedChipHeight)
            .widthIn(max = if (large) sizes.pinnedChipLargeMaxWidth else sizes.pinnedChipMaxWidth)
            .openEntry(entry.id, section, label, interaction, onClick)
            .clip(shape)
            .border(BorderStroke(sizes.hairline, CommunisTheme.palette.chipStroke), shape)
            .background(CommunisTheme.palette.raised)
            .padding(start = CommunisTheme.spacing.xxs + sizes.hairline * 2, end = CommunisTheme.spacing.sm)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EntryCover(
            cover = entry.cover,
            titleSize = CoverTitle.None,
            modifier = Modifier
                .sharedCover(coverKey(section, entry.id))
                .then(
                    if (large) {
                        Modifier.size(sizes.pinnedCoverLargeWidth, sizes.pinnedCoverLargeHeight)
                    } else {
                        Modifier.size(sizes.pinnedCoverWidth, sizes.pinnedCoverHeight)
                    },
                )
                .coverFrame(CommunisTheme.shapeTokens.coverSmall),
        )
        Spacer(Modifier.width(if (large) CommunisTheme.spacing.md else CommunisTheme.spacing.sm))
        Text(
            text = label,
            style = if (large) CommunisTheme.type.cardTitle else CommunisTheme.type.chipTitle,
            color = CommunisTheme.palette.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * "All entries" thumbnail, 40×56 dp. The 6 dp row gap is part of each tap area, so the target is
 * 46×56 with no dead space between thumbnails.
 */
@Composable
fun EntryThumbnail(entry: EntryCardUi, section: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = entry.label()
    val sizes = CommunisTheme.sizes
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .openEntry(entry.id, section, label, interaction, onClick)
            .padding(horizontal = CommunisTheme.spacing.thumbGap / 2)
            .semantics { contentDescription = label },
    ) {
        EntryCover(
            cover = entry.cover,
            titleSize = CoverTitle.Initial,
            modifier = Modifier
                .sharedCover(coverKey(section, entry.id))
                .size(sizes.thumbWidth, sizes.thumbHeight)
                .coverFrame(CommunisTheme.shapeTokens.coverSmall),
        )
    }
}

/** Card in the "See all" grid: same treatment as Recent, fluid width. */
@Composable
fun GridCard(entry: EntryCardUi, section: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = entry.label()
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .openEntry(entry.id, section, label, interaction, onClick)
            .semantics(mergeDescendants = true) {},
    ) {
        EntryCover(
            cover = entry.cover,
            titleSize = CoverTitle.Medium,
            modifier = Modifier
                .sharedCover(coverKey(section, entry.id))
                .fillMaxWidth()
                .aspectRatio(CommunisTheme.sizes.defaultCoverAspect)
                .coverFrame(CommunisTheme.shapeTokens.coverLarge),
        )
        Spacer(Modifier.height(CommunisTheme.spacing.xs))
        Text(
            text = label,
            style = CommunisTheme.type.cardTitle,
            color = CommunisTheme.palette.ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = entry.meta(),
            style = CommunisTheme.type.meta,
            color = CommunisTheme.palette.faint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Section label: Inter Tight 600 11/16 caps +12%, Muted. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = CommunisTheme.type.sectionLabel,
        color = CommunisTheme.palette.muted,
        modifier = modifier,
    )
}

private const val COVER_EDGE_ALPHA = 0.09f

/** Fake data for previews: "Frieren, episode 10" and "Perfect Days" lead. */
internal fun previewCards(): List<EntryCardUi> = listOf(
    Triple("Frieren, episode 10", "moss", 412),
    Triple("Perfect Days", "dusk", 1086),
    Triple("Aftersun", "ember", 640),
    Triple("The Left Hand of Darkness", "slate", 2210),
    Triple(null, "tide", 95),
).mapIndexed { i, (title, key, words) ->
    EntryCardUi(
        id = "id-$i",
        title = title,
        experiencedOn = LocalDate.of(2026, 12, 8 - i * 2),
        cover = CoverUi.Default(CoverPalettes.forEntry(key, "id-$i"), title),
        wordCount = words,
    )
}

@Composable
private fun CardsPreviewContent() {
    val cards = previewCards()
    val sizes = CommunisTheme.sizes
    Column(
        Modifier.padding(CommunisTheme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(CommunisTheme.spacing.md),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(CommunisTheme.spacing.md)) {
            RecentCard(cards[0], "p", sizes.recentCoverWidth * 0.7f, sizes.recentCoverHeight * 0.7f, {})
            SeeAllCard(42, sizes.recentCoverWidth * 0.7f, sizes.recentCoverHeight * 0.7f, {})
        }
        Row(horizontalArrangement = Arrangement.spacedBy(CommunisTheme.spacing.xs)) {
            cards.take(2).forEach { PinnedChip(it, "p", {}) }
        }
        Row { cards.forEach { EntryThumbnail(it, "p", {}) } }
    }
}

@Preview(showBackground = true)
@Composable
private fun EntryCardsPreview() {
    CommunisTheme(darkTheme = false) { Surface(color = CommunisTheme.palette.background) { CardsPreviewContent() } }
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EntryCardsDarkPreview() {
    CommunisTheme(darkTheme = true) { Surface(color = CommunisTheme.palette.background) { CardsPreviewContent() } }
}

/** Section heading row: label left, optional trailing (link, count). */
@Composable
fun SectionRow(title: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    val spacing = CommunisTheme.spacing
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = spacing.gutter, end = spacing.gutter, top = spacing.lg, bottom = spacing.xs)
            .heightIn(min = spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionLabel(text = title, modifier = Modifier.weight(1f).semantics { heading() })
        trailing()
    }
}
