package io.github.akileshd.communis.feature.entry.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.designsystem.CommunisColors
import io.github.akileshd.communis.core.designsystem.color.ColorMath
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.coverFor
import io.github.akileshd.communis.domain.model.Entry
import io.github.akileshd.communis.domain.model.ThreadEntry
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.repository.DiaryRepository
import kotlinx.coroutines.flow.combine
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.repository.ImageRefRepository
import io.github.akileshd.communis.domain.text.EntryText
import io.github.akileshd.communis.domain.text.Markdown
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import io.github.akileshd.communis.core.designsystem.component.InlineImageUi
import io.github.akileshd.communis.core.storage.toUi
import io.github.akileshd.communis.domain.model.InlineImage
import io.github.akileshd.communis.domain.model.Letter
import io.github.akileshd.communis.domain.text.BodyTokens
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface EntryUiState {
    data object Loading : EntryUiState
    data object Missing : EntryUiState

    @Immutable
    data class Ready(
        val id: String,
        /** The user's own title; null when the entry has none (the body is shown as is). */
        val title: String?,
        val experiencedOn: LocalDate,
        val updatedAt: Instant,
        val wordCount: Int,
        val pinned: Boolean,
        val cover: CoverUi,
        /** Width / height of the cover as shown in the hero (stored image, or the card ratio for default covers). */
        val coverAspect: Float?,
        /** The body's first quote (DECISIONS.md #85); null → short hero, no highlight. */
        val highlight: String?,
        val field: EntryField,
        val blocks: List<Markdown.Block>,
        /** Inline pictures by token id (#136); unknown ids are absent and draw nothing. */
        val images: Map<String, InlineImageUi> = emptyMap(),
        /** A letter found before its date (#160): when it opens. */
        val opensOn: LocalDate? = null,
        /** The Details marks (#166–#170); the meta block shows only when something is set. */
        val details: EntryDetails = EntryDetails.EMPTY,
        /** The thread this entry is in (#167), oldest first; empty when it is in none. */
        val thread: List<ThreadItemUi> = emptyList(),
        /** "In your Movies diary" (#234): only while that diary is shown. */
        val diary: EntryDiaryUi? = null,
    ) : EntryUiState
}

/** The diary an entry is in (#234). */
@Immutable
data class EntryDiaryUi(val id: String, val name: String)

/** One cover in the entry view's thread strip (#167). */
@Immutable
data class ThreadItemUi(val id: String, val title: String?, val experiencedOn: LocalDate, val cover: CoverUi, val isCurrent: Boolean)

/** The hero's flat colour field and the label tint on it (DECISIONS.md #83). */
@Immutable
data class EntryField(val color: Color, val label: Color) {
    companion object {
        /** Darkens [base] (hue kept) until the field ink reaches 7:1; label tint ≥ 4.5:1. */
        fun from(base: Color): EntryField {
            val ink = CommunisColors.FieldInk.toArgb()
            val field = ColorMath.fieldColor(base.toArgb(), ink)
            return EntryField(Color(field), Color(ColorMath.labelTint(field, ink)))
        }

        /** Field source: the stored accent, else (default covers, or no accent) the palette's darkest stop. */
        fun baseFor(cover: CoverUi): Color = when (cover) {
            is CoverUi.Image -> cover.accent ?: cover.palette.deep
            is CoverUi.Default -> cover.palette.deep
        }
    }
}

@HiltViewModel
class EntryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val entries: EntryRepository,
    private val imageRefs: ImageRefRepository,
    private val images: ImageStore,
    private val diaries: DiaryRepository,
    private val clock: Clock,
    private val zone: ZoneId,
) : ViewModel() {
    private val entryId: String? = savedStateHandle[ARG_ENTRY_ID]

    init {
        // Opening a letter that has arrived takes it off the top of Archive after today (#160).
        viewModelScope.launch { entryId?.let { entries.markLetterRead(it) } }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<EntryUiState> = (entryId?.let(entries::observeEntry) ?: flowOf(null))
        .flatMapLatest { entry ->
            if (entry == null) {
                flowOf(EntryUiState.Missing)
            } else {
                combine(imageRefs.observeInline(BodyTokens.imageIds(entry.body)), entries.observeThread(entry.id), diaries.diaries()) { inline, thread, list ->
                    val diary = list.firstOrNull { it.id == entry.details.diaryId && !it.hidden }?.let { EntryDiaryUi(it.id, it.name) }
                    toUi(entry, inline, thread).copy(diary = diary)
                }
            }
        }
        .catch { emit(EntryUiState.Missing) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EntryUiState.Loading)

    /** Pin or unpin (DECISIONS.md #87). */
    fun togglePin() {
        val ready = uiState.value as? EntryUiState.Ready ?: return
        viewModelScope.launch { entries.setPinned(ready.id, !ready.pinned) }
    }

    private suspend fun toUi(entry: Entry, inline: Map<String, InlineImage>, thread: List<ThreadEntry>): EntryUiState.Ready {
        val cover = images.coverFor(entry)
        val aspect = when (cover) {
            is CoverUi.Default -> null
            is CoverUi.Image -> entry.coverImageId
                ?.let { imageRefs.get(it) }
                ?.takeIf { it.width > 0 && it.height > 0 }
                ?.let { it.width.toFloat() / it.height }
        }
        return EntryUiState.Ready(
            id = entry.id,
            title = entry.title,
            experiencedOn = entry.experiencedOn,
            updatedAt = entry.updatedAt,
            wordCount = EntryText.wordCount(entry.bodyPlain),
            pinned = entry.pinned,
            cover = cover,
            coverAspect = aspect,
            highlight = EntryText.highlight(entry.body),
            field = EntryField.from(EntryField.baseFor(cover)),
            blocks = Markdown.parse(entry.body),
            images = inline.toUi(images),
            opensOn = entry.opensOn?.takeIf { Letter.isWaiting(it, clock.instant().atZone(zone).toLocalDate()) },
            details = entry.details,
            thread = thread.map { t ->
                ThreadItemUi(t.id, EntryText.displayTitle(t.title, t.bodyPrefix), t.experiencedOn, images.coverFor(t), isCurrent = t.id == entry.id)
            },
        )
    }

    companion object {
        /** Matches EntryRoute.entryId. */
        const val ARG_ENTRY_ID = "entryId"
    }
}
