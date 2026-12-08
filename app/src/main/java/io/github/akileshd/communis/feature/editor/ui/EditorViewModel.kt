package io.github.akileshd.communis.feature.editor.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.common.ApplicationScope
import io.github.akileshd.communis.domain.model.DraftContent
import io.github.akileshd.communis.domain.model.SaveDraftResult
import io.github.akileshd.communis.domain.repository.DraftRepository
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.text.MarkdownEdit
import io.github.akileshd.communis.feature.editor.domain.CoverChoice
import io.github.akileshd.communis.feature.editor.domain.SaveEntry
import io.github.akileshd.communis.feature.editor.domain.SaveEntryResult
import io.github.akileshd.communis.feature.editor.domain.SaveRequest
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class EditorError { ImageUnsupported, ImageTooLarge, ImageFailed, SaveFailed, EntryMissing }

enum class FormatAction { Bold, Italic, Quote, List }

@Immutable
data class EditorUiState(
    val isLoading: Boolean = true,
    /** True when creating; false when editing an existing entry. */
    val isNew: Boolean = true,
    val title: String = "",
    val body: TextFieldValue = TextFieldValue(""),
    val experiencedOn: LocalDate,
    /** A draft is stored for this editor session (enables "Discard draft"). */
    val hasDraft: Boolean = false,
    /** Editing an entry that has a cover image: the sheet offers "Keep". */
    val hasCoverImage: Boolean = false,
    val showCoverSheet: Boolean = false,
    val isSaving: Boolean = false,
    val error: EditorError? = null,
    /** One-shot: navigate to this entry, then call [EditorViewModel.onNavigated]. */
    val savedEntryId: String? = null,
    /** One-shot: the draft was discarded; leave the editor. */
    val closed: Boolean = false,
) {
    val canSave: Boolean get() = !isLoading && !isSaving && (title.isNotBlank() || body.text.isNotBlank())
}

/**
 * Editor (ARCHITECTURE.md -> Drafts): every change is autosaved as a draft after [AUTOSAVE_DELAY_MS]
 * and when the screen stops. Writes run on the application scope so leaving the screen never loses
 * the last keystrokes; a mutex keeps autosave and save in order, and nothing autosaves after a save
 * or discard.
 */
@HiltViewModel
class EditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val entries: EntryRepository,
    private val drafts: DraftRepository,
    private val saveEntry: SaveEntry,
    clock: Clock,
    zone: ZoneId,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private var entryId: String? = savedStateHandle[ARG_ENTRY_ID]
    private var draftId: String? = savedStateHandle[ARG_DRAFT_ID]

    private val _uiState = MutableStateFlow(EditorUiState(experiencedOn = clock.instant().atZone(zone).toLocalDate()))
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val writes = Mutex()
    private var autosaveJob: Job? = null
    private var dirty = false
    private var finished = false

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val draft = draftId?.let { drafts.get(it) } ?: entryId?.let { drafts.getForEntry(it) }
        if (draft != null) {
            draftId = draft.id
            entryId = draft.entryId
        } else {
            draftId = null
        }
        val entry = entryId?.let { entries.getEntry(it) }
        if (entryId != null && entry == null) {
            _uiState.update { it.copy(isLoading = false, error = EditorError.EntryMissing, isNew = false) }
            return
        }
        val title = draft?.title ?: entry?.title.orEmpty()
        val body = draft?.body ?: entry?.body.orEmpty()
        _uiState.update {
            it.copy(
                isLoading = false,
                isNew = entry == null,
                title = title,
                body = TextFieldValue(body, TextRange(body.length)),
                experiencedOn = draft?.experiencedOn ?: entry?.experiencedOn ?: it.experiencedOn,
                hasDraft = draft != null,
                hasCoverImage = entry?.coverImageId != null,
            )
        }
    }

    fun onTitleChange(title: String) = edit { it.copy(title = title) }

    fun onBodyChange(body: TextFieldValue) {
        val textChanged = body.text != _uiState.value.body.text
        if (textChanged) edit { it.copy(body = body) } else _uiState.update { it.copy(body = body) }
    }

    fun onDateChange(date: LocalDate) = edit { it.copy(experiencedOn = date) }

    fun onFormat(action: FormatAction) {
        val body = _uiState.value.body
        val sel = body.selection
        val r = when (action) {
            FormatAction.Bold -> MarkdownEdit.toggleInline(body.text, sel.min, sel.max, "**")
            FormatAction.Italic -> MarkdownEdit.toggleInline(body.text, sel.min, sel.max, "_")
            FormatAction.Quote -> MarkdownEdit.toggleLinePrefix(body.text, sel.min, sel.max, "> ")
            FormatAction.List -> MarkdownEdit.toggleLinePrefix(body.text, sel.min, sel.max, "- ")
        }
        edit { it.copy(body = TextFieldValue(r.text, TextRange(r.selectionStart, r.selectionEnd))) }
    }

    private fun edit(change: (EditorUiState) -> EditorUiState) {
        if (finished || _uiState.value.isLoading) return
        _uiState.update(change)
        dirty = true
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(AUTOSAVE_DELAY_MS)
            persistDraft().join()
        }
    }

    /** Called when the screen stops or the user closes it: write any pending change now. */
    fun flush() {
        autosaveJob?.cancel()
        persistDraft()
    }

    private fun persistDraft(): Job = appScope.launch {
        writes.withLock {
            if (finished || !dirty) return@withLock
            dirty = false
            val s = _uiState.value
            val result = drafts.save(draftId, DraftContent(entryId, s.title, s.body.text, s.experiencedOn))
            when (result) {
                is SaveDraftResult.Saved -> {
                    draftId = result.draft.id
                    _uiState.update { it.copy(hasDraft = true) }
                }
                SaveDraftResult.Blank -> {
                    draftId = null
                    _uiState.update { it.copy(hasDraft = false) }
                }
                SaveDraftResult.EntryNotFound -> _uiState.update { it.copy(error = EditorError.EntryMissing) }
            }
        }
    }

    fun onSaveClick() {
        if (_uiState.value.canSave) _uiState.update { it.copy(showCoverSheet = true) }
    }

    fun onDismissCoverSheet() = _uiState.update { it.copy(showCoverSheet = false) }

    fun onCoverChosen(choice: CoverChoice) {
        if (!_uiState.value.canSave) return
        autosaveJob?.cancel()
        _uiState.update { it.copy(showCoverSheet = false, isSaving = true) }
        appScope.launch {
            writes.withLock {
                val s = _uiState.value
                val result = saveEntry(
                    SaveRequest(entryId, draftId, s.title.ifBlank { null }, s.body.text, s.experiencedOn, choice),
                )
                if (result is SaveEntryResult.Saved) {
                    finished = true
                    dirty = false
                    _uiState.update { it.copy(isSaving = false, savedEntryId = result.entryId, hasDraft = false) }
                } else {
                    _uiState.update { it.copy(isSaving = false, error = result.toError()) }
                }
            }
        }
    }

    fun onDiscardDraft() {
        autosaveJob?.cancel()
        finished = true
        appScope.launch {
            writes.withLock {
                draftId?.let { drafts.discard(it) }
                draftId = null
                dirty = false
            }
            _uiState.update { it.copy(hasDraft = false, closed = true) }
        }
    }

    fun onErrorShown() = _uiState.update { it.copy(error = null) }

    fun onNavigated() = _uiState.update { it.copy(savedEntryId = null, closed = false) }

    override fun onCleared() {
        flush()
    }

    private fun SaveEntryResult.toError(): EditorError = when (this) {
        SaveEntryResult.ImageUnsupported -> EditorError.ImageUnsupported
        SaveEntryResult.ImageTooLarge -> EditorError.ImageTooLarge
        SaveEntryResult.ImageFailed -> EditorError.ImageFailed
        SaveEntryResult.EntryMissing -> EditorError.EntryMissing
        is SaveEntryResult.Failed, is SaveEntryResult.Saved -> EditorError.SaveFailed
    }

    companion object {
        /** Match EditorRoute's properties. */
        const val ARG_ENTRY_ID = "entryId"
        const val ARG_DRAFT_ID = "draftId"
        const val AUTOSAVE_DELAY_MS = 800L
    }
}
