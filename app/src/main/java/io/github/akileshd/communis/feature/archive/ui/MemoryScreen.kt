package io.github.akileshd.communis.feature.archive.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.EmptyNote
import io.github.akileshd.communis.core.designsystem.component.EntryCardUi
import io.github.akileshd.communis.core.designsystem.component.coverFrame
import io.github.akileshd.communis.core.designsystem.component.openEntry
import io.github.akileshd.communis.core.designsystem.component.previewCards
import io.github.akileshd.communis.core.designsystem.component.rememberDateFormatter
import io.github.akileshd.communis.core.designsystem.cover.CoverTitle
import io.github.akileshd.communis.core.designsystem.cover.EntryCover
import io.github.akileshd.communis.core.designsystem.motion.CoverSection
import io.github.akileshd.communis.core.designsystem.motion.coverKey
import io.github.akileshd.communis.core.designsystem.motion.rememberReducedMotion
import io.github.akileshd.communis.core.designsystem.motion.sharedCover
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.cardFor
import io.github.akileshd.communis.domain.model.Entry
import io.github.akileshd.communis.domain.model.EntrySort
import io.github.akileshd.communis.domain.model.Memories
import io.github.akileshd.communis.domain.model.OnThisDay
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.text.EntryText
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class MemoryUi(val entry: EntryCardUi, val excerpt: String, val ago: OnThisDay.Ago)

@Immutable
data class MemoryUiState(val loading: Boolean = true, /** Null: no entry is old enough. */ val memory: MemoryUi? = null, val canShuffle: Boolean = false)

/** Archive → Shuffle a memory (DECISIONS.md #158). What was shown survives rotation and process death. */
@HiltViewModel
class MemoryViewModel @Inject constructor(
    private val handle: SavedStateHandle,
    entries: EntryRepository,
    images: ImageStore,
    deletion: EntryDeletion,
    private val random: Random,
    clock: Clock,
    zone: ZoneId,
) : ViewModel() {
    private val today: LocalDate = clock.instant().atZone(zone).toLocalDate()
    private val seen = handle.getStateFlow(KEY_SEEN, emptyList<String>())
    private var poolIds: List<String> = emptyList()

    private val pool: Flow<List<Entry>> = combine(entries.observeEntries(EntrySort.EXPERIENCED_ON), deletion.hidden) { all, hidden ->
        Memories.pool(all.filterNot { it.id in hidden }, today)
    }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), replay = 1)

    val uiState: StateFlow<MemoryUiState> = combine(pool, seen) { list, shown ->
        val current = list.firstOrNull { it.id == shown.lastOrNull() }
        MemoryUiState(
            // Between opening the screen and the first pick, or after the shown one was deleted.
            loading = current == null && list.isNotEmpty(),
            memory = current?.let { MemoryUi(images.cardFor(it), EntryText.excerpt(it.title, it.bodyPlain, EXCERPT_CHARS), OnThisDay.ago(it.experiencedOn, today)) },
            canShuffle = list.size > 1,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), MemoryUiState())

    init {
        viewModelScope.launch {
            pool.collect { list ->
                poolIds = list.map { it.id }
                if (list.isNotEmpty() && seen.value.lastOrNull() !in poolIds) another()
            }
        }
    }

    fun another() {
        handle[KEY_SEEN] = ArrayList(Memories.next(poolIds, seen.value, random))
    }

    private companion object {
        const val KEY_SEEN = "seen"
        const val EXCERPT_CHARS = 400
        const val STOP_MS = 5_000L
    }
}

@Composable
fun MemoryRoute(onBack: () -> Unit, onOpenEntry: (String) -> Unit, viewModel: MemoryViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    MemoryScreen(state, onBack, onOpenEntry, viewModel::another)
}

@Composable
fun MemoryScreen(state: MemoryUiState, onBack: () -> Unit, onOpenEntry: (String) -> Unit, onAnother: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = CommunisTheme.spacing
    Column(modifier.fillMaxSize().statusBarsPadding()) {
        BackRow(onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!state.loading && state.memory == null) {
                EmptyNote(stringResource(R.string.memory_empty), Modifier.fillMaxWidth(), padding = PaddingValues(top = spacing.lg))
            }
            // A quiet crossfade from one memory to the next; a plain switch with animations off.
            val fade = if (rememberReducedMotion()) 0 else CommunisTheme.motion.short
            AnimatedContent(
                targetState = state.memory,
                transitionSpec = { fadeIn(tween(fade)) togetherWith fadeOut(tween(fade)) },
                contentKey = { it?.entry?.id },
                label = "memory",
            ) { memory -> if (memory != null) Memory(memory, onClick = { onOpenEntry(memory.entry.id) }) }
            if (state.memory != null && state.canShuffle) {
                Surface(
                    onClick = onAnother,
                    shape = CommunisTheme.shapes.small,
                    color = CommunisTheme.palette.background,
                    contentColor = CommunisTheme.palette.ink,
                    border = BorderStroke(CommunisTheme.sizes.hairline, CommunisTheme.palette.chipStroke),
                    modifier = Modifier.padding(vertical = spacing.lg).heightIn(min = CommunisTheme.sizes.touchTarget),
                ) {
                    Box(Modifier.padding(horizontal = spacing.lg, vertical = spacing.sm), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.memory_another), style = CommunisTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun Memory(memory: MemoryUi, onClick: () -> Unit) {
    val spacing = CommunisTheme.spacing
    val sizes = CommunisTheme.sizes
    val palette = CommunisTheme.palette
    val title = memory.entry.title ?: stringResource(R.string.entry_untitled)
    val interaction = remember { MutableInteractionSource() }
    Column(Modifier.widthIn(max = sizes.readingColumnMax).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        EntryCover(
            cover = memory.entry.cover,
            titleSize = CoverTitle.Large,
            modifier = Modifier
                .openEntry(memory.entry.id, CoverSection.MEMORY, title, interaction, onClick)
                .sharedCover(coverKey(CoverSection.MEMORY, memory.entry.id))
                .size(sizes.recentCoverWidth, sizes.recentCoverHeight)
                .coverFrame(CommunisTheme.shapeTokens.coverLarge),
        )
        Spacer(Modifier.height(spacing.md))
        Text(title, style = CommunisTheme.typography.titleLarge, color = palette.ink, modifier = Modifier.semantics { heading() })
        Text(
            stringResource(R.string.meta_separator, agoLabel(memory.ago), rememberDateFormatter().format(memory.entry.experiencedOn)),
            style = CommunisTheme.type.metaLarge,
            color = palette.faint,
            modifier = Modifier.padding(top = spacing.xxs),
        )
        if (memory.excerpt.isNotEmpty()) {
            Text(
                memory.excerpt,
                style = CommunisTheme.type.body,
                color = palette.reading,
                maxLines = EXCERPT_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = spacing.md).fillMaxWidth().clickable(role = Role.Button, onClick = onClick),
            )
        }
    }
}

/** "3 years ago" / "5 months ago". */
@Composable
internal fun agoLabel(ago: OnThisDay.Ago): String = when (ago) {
    is OnThisDay.Ago.Years -> pluralStringResource(R.plurals.ago_years, ago.n, ago.n)
    is OnThisDay.Ago.Months -> pluralStringResource(R.plurals.ago_months, ago.n, ago.n)
}

private const val EXCERPT_LINES = 5

private fun previewMemory() = MemoryUiState(
    loading = false,
    memory = MemoryUi(previewCards()[1], "I watched it on the train home, which feels like cheating, or like exactly the right way. The cassette tapes do half the work.", OnThisDay.Ago.Years(2)),
    canShuffle = true,
)

@Preview(showBackground = true, heightDp = 760)
@Composable
private fun MemoryPreview() {
    CommunisTheme(darkTheme = false) { Surface(color = CommunisTheme.palette.background) { MemoryScreen(previewMemory(), {}, {}, {}) } }
}

@Preview(showBackground = true, heightDp = 760, fontScale = 2f, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MemoryLargeDarkPreview() {
    CommunisTheme(darkTheme = true) { Surface(color = CommunisTheme.palette.background) { MemoryScreen(previewMemory(), {}, {}, {}) } }
}
