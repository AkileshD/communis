package io.github.akileshd.communis.feature.entry.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.component.MarkdownBody
import io.github.akileshd.communis.core.designsystem.component.rememberDateFormatter
import io.github.akileshd.communis.core.designsystem.cover.CoverPalettes
import io.github.akileshd.communis.core.designsystem.cover.CoverTitle
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.core.designsystem.cover.DefaultCover
import io.github.akileshd.communis.domain.text.Markdown
import java.time.LocalDate

@Composable
fun EntryRoute(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    viewModel: EntryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    EntryScreen(state, onBack, onEdit)
}

/**
 * Entry view (DESIGN.md): a tall header with the image centred at its original aspect ratio on a
 * surround drawn from its accent colour (#68), or the full default cover; the text below in a
 * readable column.
 */
@Composable
fun EntryScreen(
    state: EntryUiState,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = CommunisTheme.spacing
    BoxWithConstraints(modifier.fillMaxSize()) {
        val headerHeight = maxHeight * CommunisTheme.sizes.entryHeaderFraction
        when (state) {
            EntryUiState.Loading -> Unit
            EntryUiState.Missing -> Text(
                text = stringResource(R.string.entry_missing),
                style = CommunisTheme.typography.bodyLarge,
                modifier = Modifier.statusBarsPadding().padding(top = spacing.xxl * 2, start = spacing.lg),
            )
            is EntryUiState.Ready -> Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                Header(state.cover, Modifier.fillMaxWidth().height(headerHeight))
                Column(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .widthIn(max = CommunisTheme.sizes.readingColumnMax)
                        .fillMaxWidth()
                        .padding(horizontal = spacing.lg)
                        .padding(top = spacing.lg, bottom = spacing.xxl)
                        .navigationBarsPadding(),
                ) {
                    Text(
                        text = rememberDateFormatter().format(state.experiencedOn),
                        style = CommunisTheme.typography.labelMedium,
                        color = CommunisTheme.colors.onSurfaceVariant,
                    )
                    // A default cover already sets the title large; image covers get it here.
                    state.title?.takeIf { state.cover is CoverUi.Image }?.let { title ->
                        Spacer(Modifier.height(spacing.xs))
                        Text(
                            text = title,
                            style = CommunisTheme.typography.headlineLarge,
                            color = CommunisTheme.colors.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    Spacer(Modifier.height(spacing.lg))
                    MarkdownBody(state.blocks)
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = spacing.sm, vertical = spacing.xs),
        ) {
            RoundButton(onClick = onBack) {
                Icon(
                    imageVector = CommunisIcons.Back,
                    contentDescription = stringResource(R.string.nav_back),
                    modifier = Modifier.size(CommunisTheme.sizes.icon),
                )
            }
            Spacer(Modifier.weight(1f))
            if (state is EntryUiState.Ready) {
                Surface(
                    onClick = { onEdit(state.id) },
                    shape = CircleShape,
                    color = CommunisTheme.colors.background.copy(alpha = SCRIM_ALPHA),
                    contentColor = CommunisTheme.colors.onBackground,
                    modifier = Modifier.height(CommunisTheme.sizes.touchTarget),
                ) {
                    Box(Modifier.padding(horizontal = spacing.md), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.entry_edit), style = CommunisTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = CommunisTheme.colors.background.copy(alpha = SCRIM_ALPHA),
        contentColor = CommunisTheme.colors.onBackground,
        modifier = Modifier.size(CommunisTheme.sizes.touchTarget),
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun Header(cover: CoverUi, modifier: Modifier) {
    when (cover) {
        is CoverUi.Default -> DefaultCover(cover.palette, cover.title, CoverTitle.Large, modifier)
        is CoverUi.Image -> {
            val accent = cover.accent ?: cover.palette.mid
            val background = CommunisTheme.colors.background
            Box(
                modifier = modifier.drawWithCache {
                    val surround = Brush.verticalGradient(
                        0f to accent,
                        0.7f to accent.copy(alpha = 0.55f),
                        1f to background,
                    )
                    onDrawBehind {
                        drawRect(background)
                        drawRect(surround)
                    }
                },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = cover.file,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(
                            start = CommunisTheme.spacing.xl,
                            end = CommunisTheme.spacing.xl,
                            top = CommunisTheme.sizes.touchTarget,
                            bottom = CommunisTheme.spacing.lg,
                        ),
                )
            }
        }
    }
}

private const val SCRIM_ALPHA = 0.72f

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun EntryScreenPreview() {
    CommunisTheme {
        EntryScreen(
            state = EntryUiState.Ready(
                id = "e",
                title = "Perfect Days",
                experiencedOn = LocalDate.of(2026, 11, 2),
                cover = CoverUi.Default(CoverPalettes.forEntry("tide", "e"), "Perfect Days"),
                blocks = Markdown.parse("Toilets, trees and **Lou Reed**.\n\n> Next time is next time. Now is now."),
            ),
            onBack = {},
            onEdit = {},
        )
    }
}
