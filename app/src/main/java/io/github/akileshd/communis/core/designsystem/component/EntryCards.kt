package io.github.akileshd.communis.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.cover.CoverPalettes
import io.github.akileshd.communis.core.designsystem.cover.CoverTitle
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.core.designsystem.cover.EntryCover
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** One entry as a card or tile anywhere in the app. */
@Immutable
data class EntryCardUi(
    val id: String,
    /** Display title (title, else first line of the body), or null for "Untitled". */
    val title: String?,
    val experiencedOn: LocalDate,
    val cover: CoverUi,
)

/** "12 Mar 2026" in the user's locale. */
@Composable
fun rememberDateFormatter(): DateTimeFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }

@Composable
private fun EntryCardUi.label(): String = title ?: stringResource(R.string.entry_untitled)

/**
 * Home "Recent" card (provisional treatment, DECISIONS.md #70): a tall cover; default covers carry
 * the title themselves, image covers get the title in serif below; the date sits under both.
 */
@Composable
fun RecentCard(entry: EntryCardUi, width: Dp, height: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dates = rememberDateFormatter()
    val label = entry.label()
    Column(
        modifier = modifier
            .width(width)
            .clip(CommunisTheme.shapes.medium)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        EntryCover(
            cover = entry.cover,
            titleSize = CoverTitle.Large,
            modifier = Modifier
                .size(width, height)
                .clip(CommunisTheme.shapes.medium),
        )
        Spacer(Modifier.height(CommunisTheme.spacing.xs))
        if (entry.cover is CoverUi.Image) {
            Text(
                text = label,
                style = CommunisTheme.typography.titleLarge,
                color = CommunisTheme.colors.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = dates.format(entry.experiencedOn),
            style = CommunisTheme.typography.labelMedium,
            color = CommunisTheme.colors.onSurfaceVariant,
        )
    }
}

/** Last card of the Recent row. */
@Composable
fun SeeAllCard(count: Int, width: Dp, height: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = CommunisTheme.shapes.medium,
        color = CommunisTheme.colors.surfaceVariant,
        contentColor = CommunisTheme.colors.onBackground,
        modifier = modifier.size(width, height),
    ) {
        Column(
            modifier = Modifier.padding(CommunisTheme.spacing.md),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Icon(
                imageVector = CommunisIcons.Arrow,
                contentDescription = null,
                modifier = Modifier.size(CommunisTheme.sizes.icon),
            )
            Spacer(Modifier.height(CommunisTheme.spacing.sm))
            Text(stringResource(R.string.home_see_all), style = CommunisTheme.typography.headlineSmall)
            Text(
                text = pluralStringResource(R.plurals.home_entry_count, count, count),
                style = CommunisTheme.typography.labelMedium,
                color = CommunisTheme.colors.onSurfaceVariant,
            )
        }
    }
}

/** Small card for the Pinned row. */
@Composable
fun PinnedCard(entry: EntryCardUi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = entry.label()
    val sizes = CommunisTheme.sizes
    Column(
        modifier = modifier
            .width(sizes.pinnedCardWidth)
            .clip(CommunisTheme.shapes.small)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        EntryCover(
            cover = entry.cover,
            titleSize = CoverTitle.None,
            modifier = Modifier
                .size(sizes.pinnedCardWidth, sizes.pinnedCardHeight)
                .clip(CommunisTheme.shapes.small),
        )
        Spacer(Modifier.height(CommunisTheme.spacing.xxs))
        Text(
            text = label,
            style = CommunisTheme.typography.labelLarge,
            color = CommunisTheme.colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Tiny square for the "All entries" strip. */
@Composable
fun EntryThumbnail(entry: EntryCardUi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = entry.label()
    EntryCover(
        cover = entry.cover,
        titleSize = CoverTitle.Initial,
        modifier = modifier
            .size(CommunisTheme.sizes.thumbnail)
            .clip(CommunisTheme.shapes.small)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
    )
}

/** Card in the "See all" grid. */
@Composable
fun GridCard(entry: EntryCardUi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dates = rememberDateFormatter()
    val label = entry.label()
    Column(
        modifier = modifier
            .clip(CommunisTheme.shapes.small)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        EntryCover(
            cover = entry.cover,
            titleSize = CoverTitle.Medium,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(CommunisTheme.sizes.recentCardAspect)
                .clip(CommunisTheme.shapes.small),
        )
        Spacer(Modifier.height(CommunisTheme.spacing.xxs))
        if (entry.cover is CoverUi.Image) {
            Text(
                text = label,
                style = CommunisTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = dates.format(entry.experiencedOn),
            style = CommunisTheme.typography.labelMedium,
            color = CommunisTheme.colors.onSurfaceVariant,
        )
    }
}

/** Quiet section heading used on Home and Archive. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = CommunisTheme.typography.labelMedium,
        color = CommunisTheme.colors.onSurfaceVariant,
        modifier = modifier,
    )
}

internal fun previewCards(): List<EntryCardUi> = listOf(
    "Perfect Days" to "tide", "Blue Giant" to "ember", null to "moss", "Spirited Away" to "dusk",
).mapIndexed { i, (title, key) ->
    EntryCardUi(
        id = "id-$i",
        title = title,
        experiencedOn = LocalDate.of(2026, 11, 20 - i),
        cover = CoverUi.Default(CoverPalettes.forEntry(key, "id-$i"), title),
    )
}

@Preview(showBackground = true)
@Composable
private fun EntryCardsPreview() {
    CommunisTheme {
        val cards = previewCards()
        Column(Modifier.padding(CommunisTheme.spacing.md), verticalArrangement = Arrangement.spacedBy(CommunisTheme.spacing.md)) {
            Row(horizontalArrangement = Arrangement.spacedBy(CommunisTheme.spacing.sm)) {
                RecentCard(cards[0], CommunisTheme.sizes.pinnedCardWidth * 1.6f, CommunisTheme.sizes.pinnedCardHeight * 1.6f, {})
                SeeAllCard(42, CommunisTheme.sizes.pinnedCardWidth * 1.6f, CommunisTheme.sizes.pinnedCardHeight * 1.6f, {})
            }
            Row(horizontalArrangement = Arrangement.spacedBy(CommunisTheme.spacing.sm)) {
                cards.forEach { PinnedCard(it, {}) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(CommunisTheme.spacing.xxs)) {
                cards.forEach { EntryThumbnail(it, {}) }
            }
            Box(Modifier.width(CommunisTheme.sizes.gridCardMinWidth)) { GridCard(cards[1], {}) }
        }
    }
}
