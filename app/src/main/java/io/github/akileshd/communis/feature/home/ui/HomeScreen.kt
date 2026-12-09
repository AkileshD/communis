package io.github.akileshd.communis.feature.home.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.component.EntryCardUi
import io.github.akileshd.communis.core.designsystem.component.EntryThumbnail
import io.github.akileshd.communis.core.designsystem.component.PinnedCard
import io.github.akileshd.communis.core.designsystem.component.RecentCard
import io.github.akileshd.communis.core.designsystem.component.SeeAllCard
import io.github.akileshd.communis.core.designsystem.component.SectionLabel
import io.github.akileshd.communis.core.designsystem.component.previewCards

@Composable
fun HomeRoute(
    onOpenEntry: (String) -> Unit,
    onSeeAll: () -> Unit,
    onOpenProfile: () -> Unit,
    onResumeDraft: (DraftUi) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(state, onOpenEntry, onSeeAll, onOpenProfile, onResumeDraft, modifier)
}

/** Home (DECISIONS.md #58): header, Recent, Pinned (only if any), All entries, Keep writing. */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenEntry: (String) -> Unit,
    onSeeAll: () -> Unit,
    onOpenProfile: () -> Unit,
    onResumeDraft: (DraftUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = CommunisTheme.spacing
    BoxWithConstraints(modifier.fillMaxSize()) {
        val cardHeight = maxHeight * CommunisTheme.sizes.recentCardHeightFraction
        val cardWidth = cardHeight * CommunisTheme.sizes.recentCardAspect
        val ready = state as? HomeUiState.Ready
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            Header(onOpenProfile)
            when {
                state is HomeUiState.Error -> Message(stringResource(R.string.dbfail_title), stringResource(R.string.dbfail_body))
                ready == null -> Unit
                ready.isEmpty -> Message(stringResource(R.string.home_empty_title), stringResource(R.string.home_empty_body))
                else -> {
                    // Lazy rows anchor on the first visible key; when a newer entry is added in
                    // front, scroll back so the newest is what you see.
                    val recentState = rememberLazyListState()
                    val allState = rememberLazyListState()
                    val newestId = ready.recent.firstOrNull()?.id
                    LaunchedEffect(newestId) {
                        recentState.scrollToItem(0)
                        allState.scrollToItem(0)
                    }
                    Section(stringResource(R.string.home_recent))
                    LazyRow(
                        state = recentState,
                        contentPadding = PaddingValues(horizontal = spacing.lg),
                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                    ) {
                        items(ready.recent, key = { it.id }) { entry ->
                            RecentCard(entry, cardWidth, cardHeight, onClick = { onOpenEntry(entry.id) })
                        }
                        item(key = "see-all") { SeeAllCard(ready.all.size, cardWidth, cardHeight, onSeeAll) }
                    }
                    if (ready.pinned.isNotEmpty()) {
                        Section(stringResource(R.string.home_pinned))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = spacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        ) {
                            items(ready.pinned, key = { it.id }) { entry ->
                                PinnedCard(entry, onClick = { onOpenEntry(entry.id) })
                            }
                        }
                    }
                    Section(stringResource(R.string.home_all))
                    LazyRow(
                        state = allState,
                        contentPadding = PaddingValues(horizontal = spacing.lg),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xxs),
                    ) {
                        items(ready.all, key = { it.id }) { entry ->
                            EntryThumbnail(entry, onClick = { onOpenEntry(entry.id) })
                        }
                    }
                }
            }
            // Room for the Keep writing pop-up so it never covers the last row.
            Spacer(Modifier.height(if (ready?.draft != null) spacing.xxl * 2 else spacing.xl))
        }
        ready?.draft?.let { draft ->
            KeepWriting(
                draft = draft,
                onClick = { onResumeDraft(draft) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = spacing.lg, vertical = spacing.md),
            )
        }
    }
}

@Composable
private fun Header(onOpenProfile: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = CommunisTheme.spacing.md, end = CommunisTheme.spacing.md, top = CommunisTheme.spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.communis_logo),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                // keep clear of the profile button on the right, and centred on screen
                .padding(horizontal = CommunisTheme.sizes.touchTarget + CommunisTheme.spacing.sm)
                .heightIn(max = CommunisTheme.sizes.logoMaxHeight)
                .semantics { heading() },
        )
        Surface(
            onClick = onOpenProfile,
            shape = CircleShape,
            color = CommunisTheme.colors.surfaceVariant,
            contentColor = CommunisTheme.colors.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(CommunisTheme.sizes.touchTarget),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = CommunisIcons.Profile,
                    contentDescription = stringResource(R.string.nav_profile),
                    modifier = Modifier.size(CommunisTheme.sizes.icon),
                )
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    SectionLabel(
        text = title,
        modifier = Modifier
            .padding(start = CommunisTheme.spacing.lg, top = CommunisTheme.spacing.xl, bottom = CommunisTheme.spacing.sm)
            .semantics { heading() },
    )
}

@Composable
private fun Message(title: String, body: String) {
    Column(Modifier.padding(horizontal = CommunisTheme.spacing.lg, vertical = CommunisTheme.spacing.xxl)) {
        Text(title, style = CommunisTheme.typography.headlineSmall, color = CommunisTheme.colors.onBackground)
        Spacer(Modifier.height(CommunisTheme.spacing.xs))
        Text(body, style = CommunisTheme.typography.bodyMedium, color = CommunisTheme.colors.onSurfaceVariant)
    }
}

/** Small pop-up shown only while a draft exists (DECISIONS.md #58). */
@Composable
private fun KeepWriting(draft: DraftUi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = CommunisTheme.shapes.large,
        color = CommunisTheme.colors.inverseSurface,
        contentColor = CommunisTheme.colors.inverseOnSurface,
        shadowElevation = CommunisTheme.elevation.raised,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = CommunisTheme.spacing.md, vertical = CommunisTheme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_keep_writing), style = CommunisTheme.typography.labelMedium)
                Text(
                    text = draft.title ?: stringResource(R.string.entry_untitled),
                    style = CommunisTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = CommunisIcons.Arrow,
                contentDescription = null,
                modifier = Modifier.size(CommunisTheme.sizes.icon),
            )
        }
    }
}

private fun previewState(cards: List<EntryCardUi> = previewCards()) = HomeUiState.Ready(
    recent = cards,
    pinned = cards.take(2),
    all = cards + cards.map { it.copy(id = it.id + "b") },
    draft = DraftUi("d", null, "Notes on Stalker"),
)

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun HomeScreenPreview() {
    CommunisTheme { HomeScreen(previewState(), {}, {}, {}, {}) }
}

@Preview(showBackground = true, heightDp = 800, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenDarkPreview() {
    CommunisTheme(darkTheme = true) { HomeScreen(previewState(), {}, {}, {}, {}) }
}

@Preview(showBackground = true, heightDp = 600)
@Composable
private fun HomeScreenEmptyPreview() {
    CommunisTheme { HomeScreen(HomeUiState.Ready(emptyList(), emptyList(), emptyList(), null), {}, {}, {}, {}) }
}
