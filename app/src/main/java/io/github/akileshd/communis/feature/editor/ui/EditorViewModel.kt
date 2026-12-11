package io.github.akileshd.communis.feature.editor.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.common.ApplicationScope
import io.github.akileshd.communis.core.common.IdGenerator
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.ImportImageResult
import io.github.akileshd.communis.domain.model.DraftCover
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.repository.ImageRefRepository
import io.github.akileshd.communis.domain.text.PlainText
import io.github.akileshd.communis.feature.share.PendingShareHolder
import io.github.akileshd.communis.feature.share.ShareKind
import io.github.akileshd.communis.core.storage.audio.AudioImportResult
import io.github.akileshd.communis.core.storage.audio.AudioRejection
import io.github.akileshd.communis.core.storage.audio.AudioStore
import io.github.akileshd.communis.domain.repository.AudioRepository
import io.github.akileshd.communis.domain.text.BodyPieces
import io.github.akileshd.communis.domain.text.BodyTokens
import java.io.File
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

enum class EditorError {
    ImageUnsupported, ImageTooLarge, ImageFailed, SaveFailed, EntryMissing, ClipboardEmpty, WebSearchUnavailable,
    AudioNotAudio, AudioTooLarge, AudioTooLong, AudioTooShort, AudioUnreadable,
}

enum class FormatAction { Bold, Italic, Quote, List }

@Immutable
data class EditorUiState(
    val isLoading: Boolean = true,
    /** True when creating; false when editing an existing entry. */
    val isNew: Boolean = true,
    val title: String = "",
    /**
     * The whole Markdown body as [TextFieldValue.text]. Its selection is the cursor **inside text
     * piece [activePiece]** of [BodyPieces.parse] (#126): voice notes split the body into pieces,
     * each its own field. With no voice note there is one piece and the selection is global.
     */
    val body: TextFieldValue = TextFieldValue(""),
    /** Which text piece the cursor is in (index into [BodyPieces.parse]). */
    val activePiece: Int = 0,
    /** Shared audio being transcoded (0..1); null when none (#124). */
    val audioImportProgress: Float? = null,
    val experiencedOn: LocalDate,
    /** A draft is stored for this editor session (enables "Discard draft"). */
    val hasDraft: Boolean = false,
    /** Editing an entry that has a cover image: the sheet offers "Keep". */
    val hasCoverImage: Boolean = false,
    /** An image that arrived before saving (share, paste, keyboard, web), kept on the draft (#111). */
    val cover: DraftCover? = null,
    /** Its file, for the editor's thumbnail. */
    val coverFile: File? = null,
    /** An incoming image is being imported. */
    val isAddingImage: Boolean = false,
    /** A pasted/keyboard image waiting for "Replace the cover?" (one is already set). */
    val confirmReplaceUri: String? = null,
    val showCoverSheet: Boolean = false,
    val isSaving: Boolean = false,
    val error: EditorError? = null,
    /** One-shot: navigate to this entry, then call [EditorViewModel.onNavigated]. */
    val savedEntryId: String? = null,
    /** One-shot: the draft was discarded; leave the editor. */
    val closed: Boolean = false,
) {
    val canSave: Boolean get() = !isLoading && !isSaving && audioImportProgress == null && (title.isNotBlank() || body.text.isNotBlank())

    /** The body split into text pieces and voice notes, for the editor's fields and blocks. */
    val pieces: List<BodyPieces.Piece> get() = BodyPieces.parse(body.text)

    /** The sheet offers "Keep this image" when there is one to keep. */
    val canKeepCover: Boolean get() = cover != null || (!isNew && hasCoverImage)

    /** "Find on the web" searches for the title, else the body's first line (DECISIONS.md #112). */
    val webQuery: String get() = title.trim().ifEmpty {
        PlainText.fromMarkdown(body.text).lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
    }.take(WEB_QUERY_MAX)

    private companion object {
        const val WEB_QUERY_MAX = 120
    }
}

/**
 * Editor (ARCHITECTURE.md -> Drafts): every change is autosaved as a draft after [AUTOSAVE_DELAY_MS]
 * and when the screen stops. Writes run on the application scope so leaving the screen never loses
 * the last keystrokes; a mutex keeps autosave and save in order, and nothing autosaves after a save
 * or discard.
 */
@HiltViewModel
class EditorViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val entries: EntryRepository,
    private val drafts: DraftRepository,
    private val saveEntry: SaveEntry,
    private val images: ImageStore,
    private val imageRefs: ImageRefRepository,
    private val shares: PendingShareHolder,
    private val audio: AudioRepository,
    private val audioStore: AudioStore,
    ids: IdGenerator,
    clock: Clock,
    zone: ZoneId,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private var entryId: String? = savedStateHandle[ARG_ENTRY_ID]
    private var draftId: String? = savedStateHandle[ARG_DRAFT_ID]

    /**
     * Identifies this editor to [PendingShareHolder]: the route's share key for an editor opened by
     * a share, else a key of its own (kept across process death).
     */
    private val editorKey: String = savedStateHandle.get<String>(ARG_SHARE_KEY)
        ?: savedStateHandle.get<String>(KEY_EDITOR) ?: ids.newId().also { savedStateHandle[KEY_EDITOR] = it }

    private val _uiState = MutableStateFlow(EditorUiState(experiencedOn = clock.instant().atZone(zone).toLocalDate()))
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val writes = Mutex()
    private var autosaveJob: Job? = null
    private var dirty = false
    private var finished = false

    init {
        // Still waiting for an image from the browser after process death: register again (#112).
        if (savedStateHandle.get<Boolean>(KEY_AWAITING_WEB) == true) shares.awaitWeb(editorKey)
        viewModelScope.launch {
            load()
            if (_uiState.value.error == EditorError.EntryMissing) return@launch
            // Images routed to this editor (a share that opened it, or one shared back from the web).
            shares.delivery.collect { delivery ->
                if (delivery?.editorKey == editorKey) shares.claimDelivery(editorKey)?.let(::importDelivered)
            }
        }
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
                cover = draft?.cover,
                coverFile = draft?.cover?.let { c -> images.fileFor(c.imageId) },
            )
        }
    }

    fun onTitleChange(title: String) = edit { it.copy(title = title) }

    /** The whole body at once (no voice notes in it): the selection is global. */
    fun onBodyChange(body: TextFieldValue) {
        val textChanged = body.text != _uiState.value.body.text
        if (textChanged) edit { it.copy(body = body, activePiece = 0) } else _uiState.update { it.copy(body = body, activePiece = 0) }
    }

    /** Text piece [index] changed (typing, or its cursor moved): [value] is that piece alone. */
    fun onPieceChange(index: Int, value: TextFieldValue) {
        val s = _uiState.value
        val piece = s.pieces.getOrNull(index) as? BodyPieces.Piece.Text ?: return
        if (piece.text == value.text) {
            _uiState.update { it.copy(body = TextFieldValue(it.body.text, value.selection), activePiece = index) }
            return
        }
        val newBody = BodyPieces.replaceText(s.body.text, index, value.text)
        edit { it.copy(body = TextFieldValue(newBody, value.selection), activePiece = index) }
    }

    /** A finished recording (#126): placed at the cursor, on its own line. */
    fun insertVoice(audioId: String) {
        val s = _uiState.value
        if (finished || s.isLoading) return
        val (newBody, after) = BodyPieces.insertVoice(s.body.text, s.activePiece, s.body.selection.start, audioId)
        edit { it.copy(body = TextFieldValue(newBody, TextRange(0)), activePiece = after) }
    }

    /** Long-press → Delete on a voice block (asked first): out of the body, and gone if nothing else uses it. */
    fun removeVoice(audioId: String) {
        val s = _uiState.value
        if (finished || s.isLoading) return
        val newBody = BodyPieces.removeVoice(s.body.text, audioId)
        autosaveJob?.cancel()
        _uiState.update { it.copy(body = TextFieldValue(newBody, TextRange(0)), activePiece = 0) }
        dirty = true
        appScope.launch {
            writes.withLock {
                persistLocked()
                // Still in the saved entry? Then it stays until that entry is saved without it.
                discardAudio(audioId)
            }
        }
    }

    fun onDateChange(date: LocalDate) = edit { it.copy(experiencedOn = date) }

    /** Formatting applies inside the active text piece. */
    fun onFormat(action: FormatAction) {
        val s = _uiState.value
        val index = s.activePiece.takeIf { s.pieces.getOrNull(it) is BodyPieces.Piece.Text } ?: 0
        val text = (s.pieces.getOrNull(index) as? BodyPieces.Piece.Text)?.text ?: return
        val sel = s.body.selection
        val r = when (action) {
            FormatAction.Bold -> MarkdownEdit.toggleInline(text, sel.min, sel.max, "**")
            FormatAction.Italic -> MarkdownEdit.toggleInline(text, sel.min, sel.max, "_")
            FormatAction.Quote -> MarkdownEdit.toggleLinePrefix(text, sel.min, sel.max, "> ")
            FormatAction.List -> MarkdownEdit.toggleLinePrefix(text, sel.min, sel.max, "- ")
        }
        val newBody = BodyPieces.replaceText(s.body.text, index, r.text)
        edit { it.copy(body = TextFieldValue(newBody, TextRange(r.selectionStart, r.selectionEnd)), activePiece = index) }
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

    private fun persistDraft(): Job = appScope.launch { writes.withLock { persistLocked() } }

    /** Call with [writes] held. */
    private suspend fun persistLocked() {
        if (finished || !dirty) return
        dirty = false
        val s = _uiState.value
        val result = drafts.save(draftId, DraftContent(entryId, s.title, s.body.text, s.experiencedOn, s.cover))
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
                    SaveRequest(entryId, draftId, s.title.ifBlank { null }, s.body.text, s.experiencedOn, choice, s.cover),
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
                _uiState.value.cover?.let { discardImage(it.imageId) }
                // Voice notes recorded into this draft that the saved entry (if any) doesn't use.
                BodyTokens.voiceIds(_uiState.value.body.text).forEach { discardAudio(it) }
            }
            _uiState.update { it.copy(hasDraft = false, closed = true, cover = null, coverFile = null) }
        }
    }

    // --- Incoming images: share sheet, paste, keyboard, "Find on the web" (DECISIONS.md #110-#112) ---

    /** An image pasted or inserted from the keyboard into the body ([uri] already checked by the UI). */
    fun onImageReceived(uri: String) {
        val s = _uiState.value
        if (finished || s.isLoading) return
        if (s.canKeepCover) _uiState.update { it.copy(confirmReplaceUri = uri) } else importUri(uri)
    }

    fun onConfirmReplaceCover() {
        val uri = _uiState.value.confirmReplaceUri ?: return
        _uiState.update { it.copy(confirmReplaceUri = null) }
        importUri(uri)
    }

    fun onCancelReplaceCover() = _uiState.update { it.copy(confirmReplaceUri = null) }

    fun onPasteUnavailable() = _uiState.update { it.copy(error = EditorError.ClipboardEmpty) }

    /** Nothing handles ACTION_WEB_SEARCH: stop waiting; the screen hides the option. */
    fun onWebSearchUnavailable() {
        savedStateHandle[KEY_AWAITING_WEB] = false
        shares.release(editorKey)
        _uiState.update { it.copy(error = EditorError.WebSearchUnavailable) }
    }

    /** The user's search app was opened: the next shared image comes back to this editor. */
    fun onWebSearchLaunched() {
        savedStateHandle[KEY_AWAITING_WEB] = true
        shares.awaitWeb(editorKey)
    }

    private fun importUri(uri: String) = importWith { images.import(uri, ImageSource.DEVICE) }

    /** A pending shared file; the store deletes it whatever happens. */
    private fun importDelivered(delivery: PendingShareHolder.Delivery) {
        if (delivery.kind == ShareKind.Audio) {
            importAudio(delivery.file)
            return
        }
        savedStateHandle[KEY_AWAITING_WEB] = false
        importWith { images.importFile(delivery.file, ImageSource.DEVICE) }
    }

    private var audioImport: Job? = null

    /**
     * Shared audio (#124): transcoded with progress, then placed at the top of the body. Runs on
     * the application scope; [cancelAudioImport] stops it and every temp file is deleted.
     */
    private fun importAudio(file: File) {
        _uiState.update { it.copy(audioImportProgress = 0f) }
        audioImport = appScope.launch {
            val result = try {
                audioStore.importShared(file) { p -> _uiState.update { s -> if (s.audioImportProgress != null) s.copy(audioImportProgress = p) else s } }
            } finally {
                _uiState.update { it.copy(audioImportProgress = null) }
            }
            writes.withLock {
                when (result) {
                    is AudioImportResult.Refused -> _uiState.update { it.copy(error = result.why.toEditorError()) }
                    is AudioImportResult.Success -> {
                        val id = result.audio.id
                        if (finished) {
                            discardAudio(id)
                            return@withLock
                        }
                        val token = BodyTokens.voiceToken(id)
                        _uiState.update { s ->
                            val text = s.body.text
                            s.copy(body = TextFieldValue(if (text.isEmpty()) token else token + "\n" + text, TextRange(0)), activePiece = 2)
                        }
                        dirty = true
                        persistLocked()
                    }
                }
            }
        }
    }

    fun cancelAudioImport() {
        audioImport?.cancel()
        audioImport = null
        _uiState.update { it.copy(audioImportProgress = null) }
    }

    private suspend fun discardAudio(audioId: String) {
        if (audio.deleteIfUnreferenced(audioId)) audioStore.delete(listOf(audioId))
    }

    /**
     * Runs on the application scope so the image still lands on the draft if the editor is closed
     * meanwhile. The new cover is written to the draft first, then the previous pending image (if
     * any) is dropped when nothing else uses it.
     */
    private fun importWith(run: suspend () -> ImportImageResult) {
        _uiState.update { it.copy(isAddingImage = true) }
        appScope.launch {
            val result = run()
            writes.withLock {
                if (result !is ImportImageResult.Success) {
                    _uiState.update { it.copy(isAddingImage = false, error = result.toEditorError()) }
                    return@withLock
                }
                val cover = DraftCover(result.image.id, result.accentColor)
                if (finished) {
                    discardImage(cover.imageId)
                    return@withLock
                }
                val old = _uiState.value.cover
                _uiState.update { it.copy(isAddingImage = false, cover = cover, coverFile = images.fileFor(cover.imageId)) }
                dirty = true
                persistLocked()
                old?.takeIf { it.imageId != cover.imageId }?.let { discardImage(it.imageId) }
            }
        }
    }

    private suspend fun discardImage(imageId: String) {
        if (imageRefs.deleteIfUnreferenced(imageId)) images.delete(listOf(imageId))
    }

    fun onErrorShown() = _uiState.update { it.copy(error = null) }

    fun onNavigated() = _uiState.update { it.copy(savedEntryId = null, closed = false) }

    override fun onCleared() {
        flush()
        shares.release(editorKey)
    }

    private fun AudioRejection.toEditorError(): EditorError = when (this) {
        AudioRejection.NotAudio -> EditorError.AudioNotAudio
        AudioRejection.TooLarge -> EditorError.AudioTooLarge
        AudioRejection.TooLong -> EditorError.AudioTooLong
        AudioRejection.TooShort -> EditorError.AudioTooShort
        AudioRejection.Unreadable -> EditorError.AudioUnreadable
    }

    private fun ImportImageResult.toEditorError(): EditorError = when (this) {
        ImportImageResult.Unsupported -> EditorError.ImageUnsupported
        ImportImageResult.TooLarge -> EditorError.ImageTooLarge
        is ImportImageResult.Failed, is ImportImageResult.Success -> EditorError.ImageFailed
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
        const val ARG_SHARE_KEY = "shareKey"
        private const val KEY_EDITOR = "editorKey"
        private const val KEY_AWAITING_WEB = "awaitingWeb"
        const val AUTOSAVE_DELAY_MS = 800L
    }
}
