package io.github.akileshd.communis.feature.home.ui

import android.content.res.Configuration
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.EntryCardUi
import io.github.akileshd.communis.core.designsystem.component.EntryThumbnail
import io.github.akileshd.communis.core.designsystem.component.PinnedChip
import io.github.akileshd.communis.core.designsystem.component.RecentCard
import io.github.akileshd.communis.core.designsystem.component.SectionRow
import io.github.akileshd.communis.core.designsystem.component.SeeAllCard
import io.github.akileshd.communis.core.designsystem.component.ThemeSwitchButton
import io.github.akileshd.communis.core.designsystem.component.agoText
import io.github.akileshd.communis.core.designsystem.component.previewCards
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.motion.CoverSection
import io.github.akileshd.communis.core.designsystem.motion.pressScale
import java.time.Instant

@Composable
fun HomeRoute(
    onOpenEntry: (String) -> Unit,
    onSeeAll: () -> Unit,
    onResumeDraft: (DraftUi) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(state, onOpenEntry, onSeeAll, onResumeDraft, modifier)
}

/**
 * Home (DECISIONS.md #58, #79, #84, #118): header (logo left, light/dark switch right, #103), Recent (last 5
 * and See all), Pinned (larger chips, only if any), Keep writing. "Projector" treatment: covers carry the colour, UI is greyscale.
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenEntry: (String) -> Unit,
    onSeeAll: () -> Unit,
    onResumeDraft: (DraftUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = CommunisTheme.spacing
    val ready = state as? HomeUiState.Ready
    val (coverWidth, coverHeight) = recentCoverSize()
    Box(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            Header()
            when {
                state is HomeUiState.Error -> Message(stringResource(R.string.dbfail_title), stringResource(R.string.dbfail_body))
                ready == null -> Unit
                ready.isEmpty -> Message(stringResource(R.string.home_empty_title), stringResource(R.string.home_empty_body))
                else -> {
                    // When a newer entry is added in front, scroll back so the newest is what you
                    // see; but only when it changes: coming back from an entry keeps the card it was
                    // opened from, so the cover returns to it (#179).
                    val recentState = rememberPagerState { ready.recent.size + 1 }
                    val pinnedState = rememberLazyListState()
                    val newestId = ready.recent.firstOrNull()?.id
                    var shownNewestId by rememberSaveable { mutableStateOf(newestId) }
                    LaunchedEffect(newestId) {
                        if (newestId != shownNewestId) {
                            recentState.scrollToPage(0)
                            shownNewestId = newestId
                        }
                    }
                    // A new pin goes first; show it instead of keeping the old scroll anchor.
                    val newestPinId = ready.pinned.firstOrNull()?.id
                    var shownNewestPinId by rememberSaveable { mutableStateOf(newestPinId) }
                    LaunchedEffect(newestPinId) {
                        if (newestPinId != shownNewestPinId) {
                            pinnedState.scrollToItem(0)
                            shownNewestPinId = newestPinId
                        }
                    }
                    SectionRow(stringResource(R.string.home_recent)) {
                        SeeAllLink(onSeeAll)
                    }
                    RecentCarousel(ready, recentState, coverWidth, coverHeight, onOpenEntry, onSeeAll)
                    if (ready.pinned.isNotEmpty()) {
                        SectionRow(stringResource(R.string.home_pinned))
                        LazyRow(
                            state = pinnedState,
                            contentPadding = PaddingValues(horizontal = spacing.gutter),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        ) {
                            items(ready.pinned, key = { it.id }) { entry ->
                                PinnedChip(entry, CoverSection.PINNED, onClick = { onOpenEntry(entry.id) }, large = true)
                            }
                        }
                    }
                }
            }
            // Room for the Keep writing pill so it never covers the last row.
            val bottomRoom = if (ready?.draft != null) CommunisTheme.sizes.keepWritingHeight + spacing.md + spacing.lg else spacing.xl
            Spacer(Modifier.height(bottomRoom))
        }
        ready?.draft?.let { draft ->
            KeepWriting(
                draft = draft,
                onClick = { onResumeDraft(draft) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = spacing.gutter, end = spacing.gutter, bottom = spacing.md),
            )
        }
    }
}

/**
 * Recent as a centred carousel (#178): each cover snaps to the middle, one per swipe, and the
 * neighbours peek in at `sizes.recentSideScale`. See all is the last card.
 */
@Composable
private fun RecentCarousel(
    ready: HomeUiState.Ready,
    state: PagerState,
    coverWidth: Dp,
    coverHeight: Dp,
    onOpenEntry: (String) -> Unit,
    onSeeAll: () -> Unit,
) {
    val sides = CommunisTheme.sizes.recentSideScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        HorizontalPager(
            state = state,
            pageSize = PageSize.Fixed(coverWidth),
            contentPadding = PaddingValues(horizontal = ((maxWidth - coverWidth) / 2).coerceAtLeast(CommunisTheme.spacing.gutter)),
            pageSpacing = CommunisTheme.spacing.md,
            flingBehavior = PagerDefaults.flingBehavior(state, pagerSnapDistance = PagerSnapDistance.atMost(1)),
            key = { page -> ready.recent.getOrNull(page)?.id ?: "see-all" },
            verticalAlignment = Alignment.Top,
        ) { page ->
            val scaled = Modifier.graphicsLayer {
                val distance = abs((state.currentPage - page) + state.currentPageOffsetFraction).coerceAtMost(1f)
                val scale = 1f - (1f - sides) * distance
                scaleX = scale
                scaleY = scale
            }
            val entry = ready.recent.getOrNull(page)
            if (entry != null) {
                RecentCard(entry, CoverSection.RECENT, coverWidth, coverHeight, onClick = { onOpenEntry(entry.id) }, modifier = scaled)
            } else {
                SeeAllCard(ready.all.size, coverWidth, coverHeight, onSeeAll, modifier = scaled)
            }
        }
    }
}

/**
 * Recent cover size: 214×272 dp at the reference screen, scaled so cover + title + meta is ≈ 50% (#118) of
 * the window height. Larger text shrinks the cover rather than the text.
 */
@Composable
private fun recentCoverSize(): Pair<Dp, Dp> {
    val sizes = CommunisTheme.sizes
    val type = CommunisTheme.type
    val density = LocalDensity.current
    val windowHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val text = with(density) { type.cardTitle.lineHeight.toDp() + type.meta.lineHeight.toDp() } + CommunisTheme.spacing.xs
    val height = (windowHeight * sizes.recentCardHeightFraction - text).coerceAtLeast(sizes.recentCoverHeight / 2)
    return height * (sizes.recentCoverWidth / sizes.recentCoverHeight) to height
}

@Composable
private fun Header() {
    val sizes = CommunisTheme.sizes
    val spacing = CommunisTheme.spacing
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .heightIn(min = sizes.headerHeight)
            .padding(start = spacing.gutter, end = spacing.md - (sizes.touchTarget - sizes.avatar) / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The owner's wide logo, unchanged (design/logo); left-aligned, height set by the header.
        Image(
            painter = painterResource(R.drawable.communis_logo),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Fit,
            alignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f, fill = false)
                .heightIn(max = minOf(sizes.logoMaxHeight, sizes.headerHeight - spacing.md))
                .semantics { heading() },
        )
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.width(spacing.sm))
        ThemeSwitchButton()
    }
}

@Composable
private fun SeeAllLink(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = CommunisTheme.sizes.touchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = CommunisTheme.spacing.xs),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Text(
            text = stringResource(R.string.home_see_all),
            style = CommunisTheme.type.link,
            color = CommunisTheme.palette.accentText,
        )
    }
}

@Composable
private fun Message(title: String, body: String) {
    Column(Modifier.padding(horizontal = CommunisTheme.spacing.gutter, vertical = CommunisTheme.spacing.xxl)) {
        Text(title, style = CommunisTheme.typography.headlineSmall, color = CommunisTheme.palette.ink)
        Spacer(Modifier.height(CommunisTheme.spacing.xs))
        Text(body, style = CommunisTheme.typography.bodyMedium, color = CommunisTheme.palette.muted)
    }
}

/** Keep writing pill (DECISIONS.md #58): Ink surface, pencil, label + draft title, time on the right. */
@Composable
private fun KeepWriting(draft: DraftUi, onClick: () -> Unit, modifier: Modifier = Modifier, now: Instant = remember(draft.updatedAt) { Instant.now() }) {
    val palette = CommunisTheme.palette
    val type = CommunisTheme.type
    val spacing = CommunisTheme.spacing
    val title = draft.title ?: stringResource(R.string.entry_untitled)
    val ago = agoText(draft.updatedAt, now)
    val spoken = stringResource(R.string.home_resume_draft, title, ago)
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = CommunisTheme.shapeTokens.keepWriting,
        color = palette.inverseSurface,
        contentColor = palette.onInverseSurface,
        interactionSource = interaction,
        modifier = modifier
            .pressScale(interaction)
            .fillMaxWidth()
            .heightIn(min = CommunisTheme.sizes.keepWritingHeight)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(CommunisIcons.Pencil, contentDescription = null, modifier = Modifier.size(CommunisTheme.sizes.icon - spacing.xxs))
            Spacer(Modifier.width(spacing.sm))
            Text(stringResource(R.string.home_keep_writing), style = type.action)
            Text(
                text = stringResource(R.string.home_keep_writing_title, title),
                style = type.actionDetail,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(spacing.xs))
            Text(ago, style = type.meta, color = palette.inverseMeta, maxLines = 1)
        }
    }
}

private fun previewState(cards: List<EntryCardUi> = previewCards()) = HomeUiState.Ready(
    recent = cards,
    pinned = cards.drop(2).take(2),
    all = cards + cards.map { it.copy(id = it.id + "b") },
    draft = DraftUi("d", null, "Severance, S2 finale", Instant.now().minusSeconds(2 * 3600)),
)

@Preview(showBackground = true, heightDp = 812, widthDp = 375)
@Composable
private fun HomeScreenPreview() {
    CommunisTheme(darkTheme = false) { Surface(color = CommunisTheme.palette.background) { HomeScreen(previewState(), {}, {}, {}) } }
}

@Preview(showBackground = true, heightDp = 812, widthDp = 375, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenDarkPreview() {
    CommunisTheme(darkTheme = true) { Surface(color = CommunisTheme.palette.background) { HomeScreen(previewState(), {}, {}, {}) } }
}

@Preview(showBackground = true, heightDp = 812, widthDp = 375, fontScale = 2f, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenLargeTextPreview() {
    CommunisTheme(darkTheme = true) { Surface(color = CommunisTheme.palette.background) { HomeScreen(previewState(), {}, {}, {}) } }
}

@Preview(showBackground = true, heightDp = 600)
@Composable
private fun HomeScreenEmptyPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) {
            HomeScreen(HomeUiState.Ready(emptyList(), emptyList(), emptyList(), null), {}, {}, {})
        }
    }
}
