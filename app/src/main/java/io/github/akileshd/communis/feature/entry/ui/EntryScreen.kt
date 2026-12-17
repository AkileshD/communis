package io.github.akileshd.communis.feature.entry.ui

import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisColors
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.TextAction
import io.github.akileshd.communis.core.designsystem.component.MarkdownBody
import io.github.akileshd.communis.core.designsystem.component.BodyImages
import io.github.akileshd.communis.core.designsystem.component.editedText
import io.github.akileshd.communis.core.designsystem.component.rememberDateFormatter
import io.github.akileshd.communis.core.designsystem.component.rememberLongDateFormatter
import io.github.akileshd.communis.core.designsystem.component.wordCountText
import io.github.akileshd.communis.core.designsystem.cover.CoverPalettes
import io.github.akileshd.communis.core.designsystem.cover.CoverTitle
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.core.designsystem.cover.DefaultCover
import io.github.akileshd.communis.core.designsystem.component.CommunisMenu
import io.github.akileshd.communis.core.designsystem.component.CommunisMenuItem
import io.github.akileshd.communis.core.designsystem.component.LightStatusBarIcons
import io.github.akileshd.communis.core.designsystem.component.StatusBarRule
import io.github.akileshd.communis.core.designsystem.component.LocalEntryActions
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.motion.LocalCoverOrigin
import io.github.akileshd.communis.core.designsystem.motion.coverKey
import io.github.akileshd.communis.core.designsystem.motion.sharedCover
import io.github.akileshd.communis.domain.text.EntryText
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.details.Experience
import io.github.akileshd.communis.domain.details.FavouriteMoment
import io.github.akileshd.communis.domain.details.FixedStamp
import io.github.akileshd.communis.domain.details.Stamp
import io.github.akileshd.communis.domain.text.Markdown
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.akileshd.communis.feature.export.ui.ExportPdf
import io.github.akileshd.communis.feature.export.ui.ExportViewModel
import io.github.akileshd.communis.feature.voice.ui.VoiceActions
import io.github.akileshd.communis.feature.voice.ui.VoiceBlock
import io.github.akileshd.communis.feature.voice.ui.VoiceUiState
import io.github.akileshd.communis.feature.voice.ui.VoiceViewModel
import java.time.Instant
import java.time.LocalDate

@Composable
fun EntryRoute(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onQuoteCard: (String) -> Unit,
    onOpenEntry: (String) -> Unit = {},
    onOpenDiary: (String) -> Unit = {},
    viewModel: EntryViewModel = hiltViewModel(),
    voice: VoiceViewModel = hiltViewModel(),
    export: ExportViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val voiceState by voice.uiState.collectAsStateWithLifecycle()
    val ready = state as? EntryUiState.Ready
    LaunchedEffect(ready?.blocks) {
        voice.setBodyVoiceIds(ready?.blocks.orEmpty().filterIsInstance<Markdown.Block.Voice>().map { it.audioId }.distinct())
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { voice.onBackground() }
    val actions = LocalEntryActions.current
    EntryScreen(
        state = state,
        onBack = onBack,
        onEdit = onEdit,
        onTogglePin = viewModel::togglePin,
        onAddToFolder = actions::addToFolder,
        onQuoteCard = onQuoteCard,
        onSavePdf = export::ask,
        onDelete = { id, title ->
            actions.delete(id, title)
            onBack()
        },
        voice = voiceState,
        voiceActions = VoiceActions.of(voice),
        onOpenEntry = onOpenEntry,
        onOpenDiary = onOpenDiary,
    )
    if (ready != null) ExportPdf(ready.id, ready.title, ready.experiencedOn, export)
}

/**
 * Entry view (DESIGN.md → Visual system → Entry view): a flat field in the entry's own colour with
 * the image centred at its original ratio and the user's highlight under it; then date, title, meta
 * and the body in a Literata reading column.
 */
@Composable
fun EntryScreen(
    state: EntryUiState,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onTogglePin: () -> Unit,
    modifier: Modifier = Modifier,
    onAddToFolder: (String) -> Unit = {},
    onQuoteCard: (String) -> Unit = {},
    onSavePdf: () -> Unit = {},
    onDelete: (String, String?) -> Unit = { _, _ -> },
    voice: VoiceUiState = VoiceUiState(),
    voiceActions: VoiceActions = VoiceActions(),
    onOpenEntry: (String) -> Unit = {},
    onOpenDiary: (String) -> Unit = {},
) {
    val spacing = CommunisTheme.spacing
    val scroll = rememberScrollState()
    var heroPx by remember { mutableIntStateOf(0) }
    // Status bar icons follow what is under them (#180): light on the field, the theme's on the page.
    val statusBarPx = WindowInsets.statusBars.getTop(LocalDensity.current)
    val dark = CommunisTheme.palette.isDark
    val ready = state is EntryUiState.Ready
    val lightIcons by remember(statusBarPx, dark, ready) {
        derivedStateOf { StatusBarRule.iconsLight(if (ready) heroPx - scroll.value else 0, statusBarPx, dark) }
    }
    LightStatusBarIcons(lightIcons)
    Box(modifier.fillMaxSize()) {
        when (state) {
            EntryUiState.Loading -> Unit
            EntryUiState.Missing -> Text(
                text = stringResource(R.string.entry_missing),
                style = CommunisTheme.typography.bodyLarge,
                color = CommunisTheme.palette.ink,
                modifier = Modifier.statusBarsPadding().padding(top = spacing.xxl * 2, start = spacing.lg),
            )
            is EntryUiState.Ready -> {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scroll),
                ) {
                    Hero(state, scroll, Modifier.onSizeChanged { heroPx = it.height })
                    Body(state, voice, voiceActions, onOpenEntry, onOpenDiary)
                }
            }
        }
        Controls(state, onBack, onEdit, onTogglePin, onAddToFolder, onQuoteCard, onSavePdf, onDelete)
    }
}

/**
 * Field fades in over 180 ms, the highlight 60 ms later (DESIGN.md → Motion). Scrolling down, the
 * image shrinks, fades and drifts at half speed until the hero has gone, so the text takes over (#178).
 */
@Composable
private fun Hero(state: EntryUiState.Ready, scroll: ScrollState, modifier: Modifier = Modifier) {
    val sizes = CommunisTheme.sizes
    val motion = CommunisTheme.motion
    val fieldAlpha = remember { Animatable(0f) }
    val highlightAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) { fieldAlpha.animateTo(1f, tween(motion.fieldFade)) }
    LaunchedEffect(Unit) { highlightAlpha.animateTo(1f, tween(motion.fieldFade, delayMillis = motion.highlightDelay)) }
    val field = state.field
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (state.highlight != null) sizes.heroWithHighlight else sizes.heroPlain)
            .drawBehind { drawRect(field.color.copy(alpha = fieldAlpha.value)) },
    ) {
        val imageMaxWidth = maxWidth - sizes.heroImageInset
        val heroPx = constraints.minHeight.coerceAtLeast(1).toFloat()
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = sizes.heroControl + CommunisTheme.spacing.md, bottom = CommunisTheme.spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            HeroImage(
                state,
                imageMaxWidth,
                Modifier.graphicsLayer {
                    val t = (scroll.value / heroPx).coerceIn(0f, 1f)
                    val scale = 1f - (1f - sizes.heroCollapsedScale) * t
                    scaleX = scale
                    scaleY = scale
                    alpha = 1f - t
                    translationY = scroll.value * PARALLAX
                },
            )
            state.highlight?.let { highlight ->
                Column(
                    Modifier
                        .graphicsLayer { alpha = highlightAlpha.value }
                        .padding(top = CommunisTheme.spacing.lg, start = CommunisTheme.spacing.xl, end = CommunisTheme.spacing.xl)
                        .widthIn(max = CommunisTheme.sizes.readingColumnMax),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(text = highlight, style = CommunisTheme.type.highlight, color = CommunisColors.FieldInk)
                    Spacer(Modifier.height(CommunisTheme.spacing.sm))
                    Text(
                        text = stringResource(R.string.entry_highlight_label).uppercase(),
                        style = CommunisTheme.type.sectionLabel,
                        color = field.label,
                    )
                }
            }
        }
    }
}

/** Image at its original ratio (max width screen − 72 dp, max height 220 dp), hairline + soft shadow. */
@Composable
private fun HeroImage(state: EntryUiState.Ready, maxWidth: Dp, modifier: Modifier = Modifier) {
    val sizes = CommunisTheme.sizes
    val shape = CommunisTheme.shapeTokens.coverLarge
    val aspect = state.coverAspect ?: if (state.cover is CoverUi.Default) sizes.defaultCoverAspect else FALLBACK_ASPECT
    val width = minOf(maxWidth, sizes.heroImageMaxHeight * aspect)
    val height = width / aspect
    val origin = LocalCoverOrigin.current
    val frame = modifier
        .sharedCover(origin.section?.let { coverKey(it, state.id) })
        .size(width, height)
        .shadow(sizes.heroImageShadow, shape, clip = false)
        .clip(shape)
        .border(BorderStroke(sizes.hairline, CommunisColors.CoverEdge.copy(alpha = HERO_EDGE_ALPHA)), shape)
    when (val cover = state.cover) {
        is CoverUi.Default -> DefaultCover(cover.palette, cover.title, CoverTitle.Large, frame)
        is CoverUi.Image -> Box(frame.background(state.field.color)) {
            AsyncImage(
                model = cover.file,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Below the field, on the page background with 24 dp sides: date, title, meta, hairline, body. */
@Composable
private fun Body(state: EntryUiState.Ready, voice: VoiceUiState, actions: VoiceActions, onOpenEntry: (String) -> Unit, onOpenDiary: (String) -> Unit) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier
                .widthIn(max = CommunisTheme.sizes.readingColumnMax)
                .fillMaxWidth()
                .padding(start = spacing.lg, end = spacing.lg, top = spacing.lg, bottom = spacing.xxl),
        ) {
            Text(
                text = rememberLongDateFormatter().format(state.experiencedOn).uppercase(),
                style = CommunisTheme.type.entryDate,
                color = palette.accentText,
            )
            // A default cover already sets the title (#76); image covers get it here.
            state.title?.takeIf { state.cover is CoverUi.Image }?.let { title ->
                Spacer(Modifier.height(spacing.xs))
                Text(
                    text = title,
                    style = CommunisTheme.type.entryTitle,
                    color = palette.ink,
                    modifier = Modifier.semantics { heading() },
                )
            }
            Spacer(Modifier.height(spacing.xs))
            Text(
                text = stringResource(
                    R.string.meta_separator,
                    wordCountText(state.wordCount),
                    stringResource(R.string.entry_edited, editedText(state.updatedAt)),
                ),
                style = CommunisTheme.type.metaLarge,
                color = palette.faint,
            )
            state.opensOn?.let { date ->
                Text(
                    stringResource(R.string.letter_opens_on, rememberDateFormatter().format(date)),
                    style = CommunisTheme.type.metaLarge,
                    color = palette.accentText,
                    modifier = Modifier.padding(top = spacing.xxs),
                )
            }
            // The diary (#234): one quiet link line; tap opens that tab.
            state.diary?.let { d ->
                TextAction(stringResource(R.string.diary_in, d.name), { onOpenDiary(d.id) })
            }
            // Details (#166–#170): only when something is set.
            DetailsMeta(state.details)
            Spacer(Modifier.height(spacing.md))
            HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = palette.hairline)
            Spacer(Modifier.height(spacing.lg))
            var viewing by rememberSaveable { mutableStateOf<String?>(null) }
            viewing?.let { id ->
                val token = state.blocks.filterIsInstance<Markdown.Block.Image>().firstOrNull { it.token.id == id }?.token
                state.images[id]?.let { img -> ImageViewer(img.copy(caption = token?.caption), onClose = { viewing = null }) }
            }
            MarkdownBody(state.blocks, images = BodyImages(state.images, onOpen = { viewing = it })) { id ->
                // Voice notes sit where they were recorded; Mark while playing adds a marker (#125).
                voice.notes[id]?.let { note ->
                    val p = voice.playback
                    val mine = p.audioId == id
                    VoiceBlock(
                        note = note,
                        isPlaying = mine && p.playing,
                        positionMs = if (mine) p.positionMs else 0,
                        onTogglePlay = { actions.togglePlay(id) },
                        onSeek = { actions.seek(id, it) },
                        onRenameMarker = actions.renameMarker,
                        onDeleteMarker = actions.deleteMarker,
                        onMark = { actions.markAtPlayback(id) },
                        unavailable = mine && p.error,
                        modifier = Modifier.padding(vertical = spacing.xs),
                    )
                }
            }
            // The thread (#167), after the body.
            ThreadStrip(state.thread, onOpenEntry, Modifier.padding(top = spacing.xl))
        }
    }
}

/** Back · Pin · More as 44 dp circles (Night at 35%) 16 dp from the edges, each in a 48 dp target. */
@Composable
private fun Controls(
    state: EntryUiState,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onTogglePin: () -> Unit,
    onAddToFolder: (String) -> Unit,
    onQuoteCard: (String) -> Unit,
    onSavePdf: () -> Unit,
    onDelete: (String, String?) -> Unit,
) {
    val sizes = CommunisTheme.sizes
    val edge = CommunisTheme.spacing.md - (sizes.touchTarget - sizes.heroControl) / 2
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = edge, vertical = CommunisTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton(CommunisIcons.Back, stringResource(R.string.nav_back), onClick = onBack)
        Spacer(Modifier.weight(1f))
        if (state is EntryUiState.Ready) {
            val pinLabel = stringResource(if (state.pinned) R.string.entry_unpin else R.string.entry_pin)
            RoundButton(
                icon = CommunisIcons.Pin,
                label = pinLabel,
                tint = if (state.pinned) CommunisTheme.palette.accent else CommunisColors.FieldInk,
                onClick = onTogglePin,
            )
            var menuOpen by rememberSaveable { mutableStateOf(false) }
            Box {
                RoundButton(CommunisIcons.More, stringResource(R.string.entry_more), onClick = { menuOpen = true })
                CommunisMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                    CommunisMenuItem(CommunisIcons.Pencil, stringResource(R.string.entry_edit), onClick = {
                        menuOpen = false
                        onEdit(state.id)
                    })
                    CommunisMenuItem(CommunisIcons.Folder, stringResource(R.string.action_add_to_folder), onClick = {
                        menuOpen = false
                        onAddToFolder(state.id)
                    })
                    // Only when there is a highlight to set large (#144).
                    if (state.highlight != null) {
                        CommunisMenuItem(CommunisIcons.Quote, stringResource(R.string.quote_card), onClick = {
                            menuOpen = false
                            onQuoteCard(state.id)
                        })
                    }
                    CommunisMenuItem(CommunisIcons.Page, stringResource(R.string.pdf_title), onClick = {
                        menuOpen = false
                        onSavePdf()
                    })
                    CommunisMenuItem(CommunisIcons.Trash, stringResource(R.string.action_delete), destructive = true, onClick = {
                        menuOpen = false
                        onDelete(state.id, state.title)
                    })
                }
            }
        }
    }
}

@Composable
private fun RoundButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = CommunisColors.FieldInk,
) {
    val sizes = CommunisTheme.sizes
    Box(
        modifier = Modifier
            .size(sizes.touchTarget)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Surface(shape = CircleShape, color = CommunisColors.FieldControl, contentColor = tint, modifier = Modifier.size(sizes.heroControl)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(sizes.icon - CommunisTheme.spacing.xxs))
            }
        }
    }
}

/** The hero image drifts down at this fraction of the scroll, so it seems to sink as it shrinks. */
private const val PARALLAX = 0.5f
private const val HERO_EDGE_ALPHA = 0.10f
private const val FALLBACK_ASPECT = 1.5f

private fun previewState(title: String, key: String, body: String, words: Int, pinned: Boolean): EntryUiState.Ready {
    val cover = CoverUi.Default(CoverPalettes.forEntry(key, title), title)
    return EntryUiState.Ready(
        id = title,
        title = title,
        experiencedOn = LocalDate.of(2026, 12, 6),
        updatedAt = Instant.now(),
        wordCount = words,
        pinned = pinned,
        cover = cover,
        coverAspect = null,
        highlight = EntryText.highlight(body),
        field = EntryField.from(EntryField.baseFor(cover)),
        blocks = Markdown.parse(body),
    )
}

private val perfectDays = previewState(
    "Perfect Days", "dusk",
    "> \"Next time is next time. Now is now.\" He says it like a rule he made for himself.\n\n" +
        "I watched it on the train home, which feels like cheating, or like exactly the right way. " +
        "Hirayama's mornings are the same shot every day and somehow never the same scene.\n\nThe cassette tapes do half the work.",
    1086, pinned = true,
)

private fun threadOfThree(): List<ThreadItemUi> = listOf(9, 10, 11).map { n ->
    val t = "Frieren, episode $n"
    ThreadItemUi(t, t, LocalDate.of(2026, 12, n - 5), CoverUi.Default(CoverPalettes.forEntry("moss", t), t), isCurrent = n == 10)
}

private val frieren = previewState(
    "Frieren, episode 10", "moss",
    "What gets me is how little the episode raises its voice. The whole fight is staged like a held breath, " +
        "and the payoff is **one line** about patience.\n\n> Time isn't the enemy in this show.\n\nThe score drops out right before.",
    412, pinned = false,
).copy(
    details = EntryDetails(stamps = listOf(Stamp.Fixed(FixedStamp.STAYED)), experience = Experience.AGAIN, moment = FavouriteMoment(4360, "Himmel's statue")),
    diary = EntryDiaryUi("m", "Movies"),
    thread = threadOfThree(),
)

@Preview(showBackground = true, heightDp = 812, widthDp = 375, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EntryFilmDarkPreview() {
    CommunisTheme(darkTheme = true) { Surface(color = CommunisTheme.palette.background) { EntryScreen(perfectDays, {}, {}, {}) } }
}

@Preview(showBackground = true, heightDp = 812, widthDp = 375, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EntryAnimeDarkPreview() {
    CommunisTheme(darkTheme = true) { Surface(color = CommunisTheme.palette.background) { EntryScreen(frieren, {}, {}, {}) } }
}

@Preview(showBackground = true, heightDp = 812, widthDp = 375)
@Composable
private fun EntryFilmLightPreview() {
    CommunisTheme(darkTheme = false) { Surface(color = CommunisTheme.palette.background) { EntryScreen(perfectDays, {}, {}, {}) } }
}

@Preview(showBackground = true, heightDp = 812, widthDp = 375, fontScale = 2f)
@Composable
private fun EntryLargeTextPreview() {
    CommunisTheme(darkTheme = false) { Surface(color = CommunisTheme.palette.background) { EntryScreen(frieren.copy(highlight = null), {}, {}, {}) } }
}
