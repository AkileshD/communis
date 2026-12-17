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
import io.github.akileshd.communis.core.storage.drawing.DrawingStore
import io.github.akileshd.communis.core.storage.camera.CameraFiles
import io.github.akileshd.communis.domain.repository.AudioRepository
import io.github.akileshd.communis.domain.text.BodyPieces
import io.github.akileshd.communis.domain.text.BodyTokens
import java.io.File
import io.github.akileshd.communis.domain.model.DraftContent
import io.github.akileshd.communis.domain.model.NewEntryRelations
import io.github.akileshd.communis.domain.model.SaveDraftResult
import io.github.akileshd.communis.domain.repository.DraftRepository
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.repository.FolderRepository
import io.github.akileshd.communis.core.storage.coverFor
import io.github.akileshd.communis.domain.details.Experience
import io.github.akileshd.communis.domain.details.Stamp
import io.github.akileshd.communis.domain.model.EntrySort
import io.github.akileshd.communis.domain.model.ThreadEntry
import io.github.akileshd.communis.domain.text.EntryText
import io.github.akileshd.communis.feature.editor.details.DiaryChoiceUi
import io.github.akileshd.communis.domain.repository.DiaryRepository
import io.github.akileshd.communis.feature.editor.details.DetailsUi
import io.github.akileshd.communis.feature.editor.details.LinkRowUi
import io.github.akileshd.communis.feature.editor.details.LinkSheetUi
import io.github.akileshd.communis.feature.editor.details.LinkedEntryUi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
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
import java.io.IOException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.ExperimentalCoroutinesApi
import io.github.akileshd.communis.core.designsystem.component.InlineImageUi
import io.github.akileshd.communis.core.storage.toUi
import io.github.akileshd.communis.domain.model.ImageLayout
import io.github.akileshd.communis.domain.model.ImageLimit
import io.github.akileshd.communis.domain.model.Letter
import io.github.akileshd.communis.domain.model.ImageToken
import io.github.akileshd.communis.domain.model.DrawLimits
import io.github.akileshd.communis.domain.model.DrawPage
import io.github.akileshd.communis.domain.model.DrawingRef
import io.github.akileshd.communis.domain.repository.DrawingRepository
import io.github.akileshd.communis.feature.drawing.domain.DrawingHost
import io.github.akileshd.communis.feature.drawing.domain.DrawingSession
import io.github.akileshd.communis.feature.drawing.domain.SavedDrawing
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class EditorError {
    ImageUnsupported, ImageTooLarge, ImageFailed, SaveFailed, EntryMissing, ClipboardEmpty, WebSearchUnavailable,
    ImageLimitReached, CameraFailed, CameraUnavailable, DrawingFailed,
    AudioNotAudio, AudioTooLarge, AudioTooLong, AudioTooShort, AudioUnreadable,
}

/** Where a photo from the camera app goes (#141). */
enum class CaptureTarget { Inline, Cover }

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
    /** A letter to later (#160): the date it opens; null for an ordinary entry. */
    val opensOn: LocalDate? = null,
    val today: LocalDate = experiencedOn,
    /** A draft is stored for this editor session (enables "Discard draft"). */
    val hasDraft: Boolean = false,
    /** Editing an entry that has a cover image: the sheet offers "Keep". */
    val hasCoverImage: Boolean = false,
    /** An image that arrived before saving (share, paste, keyboard, web), kept on the draft (#111). */
    val cover: DraftCover? = null,
    /** Its file, for the editor's thumbnail. */
    val coverFile: File? = null,
    /** An incoming cover image is being imported. */
    val isAddingImage: Boolean = false,
    /** Inline images being imported (#136); shown as a quiet line. */
    val addingInline: Int = 0,
    /** Inline pictures in the body by token id (#136); unknown ids are absent. */
    val images: Map<String, InlineImageUi> = emptyMap(),
    /** The drawing screen is open on this (#142); it covers the editor. */
    val drawing: DrawingSession? = null,
    /** The cover on offer is a drawing: the sheet says Edit and Remove drawing (#143). */
    val coverIsDrawing: Boolean = false,
    /** The tapped inline image (a piece index); its chip row shows under it. */
    val selectedImage: Int? = null,
    val showCoverSheet: Boolean = false,
    val isSaving: Boolean = false,
    val error: EditorError? = null,
    /** One-shot: navigate to this entry, then call [EditorViewModel.onNavigated]. */
    val savedEntryId: String? = null,
    /** What was saved is a letter that waits: go back instead of showing it. */
    val savedLetter: Boolean = false,
    /** One-shot: the draft was discarded; leave the editor. */
    val closed: Boolean = false,
    /** The Details row (#172) and its link sheet. */
    val details: DetailsUi = DetailsUi(),
) {
    /** The "Opens …" chip shows while the letter still waits; one that has arrived is edited like any entry. */
    val letterDate: LocalDate? get() = opensOn?.takeIf { Letter.isWaiting(it, today) }

    val canSave: Boolean get() = !isLoading && !isSaving && audioImportProgress == null && (title.isNotBlank() || body.text.isNotBlank())

    /** The body split into text pieces and voice notes, for the editor's fields and blocks. */
    val pieces: List<BodyPieces.Piece> get() = BodyPieces.parse(body.text)

    /** Pictures in the body, counted against the per-entry limit (#138). */
    val imageCount: Int get() = BodyTokens.imageCount(body.text)

    val imagesLeft: Int get() = ImageLimit.remaining(imageCount)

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
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class EditorViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val entries: EntryRepository,
    private val drafts: DraftRepository,
    private val folders: FolderRepository,
    private val saveEntry: SaveEntry,
    private val images: ImageStore,
    private val imageRefs: ImageRefRepository,
    private val shares: PendingShareHolder,
    private val audio: AudioRepository,
    private val audioStore: AudioStore,
    private val drawingFiles: DrawingStore,
    private val camera: CameraFiles,
    private val drawings: DrawingRepository,
    private val diaries: DiaryRepository,
    private val ids: IdGenerator,
    clock: Clock,
    zone: ZoneId,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel(), DrawingHost {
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

    /** The saved entry's own cover image, if any. */
    private var entryCoverId: String? = null
    private var autosaveJob: Job? = null
    private var dirty = false
    private var finished = false

    // Details row state (#167, #175). Declared before init: load() can reach observeDetails()
    // synchronously on Main.immediate, before properties declared further down are initialised.
    /** Members of the thread this editor's entry is in (or would join), never offered by the link sheet. */
    private var threadIds: Set<String> = emptySet()
    private val pendingLink = MutableStateFlow<String?>(null)
    private val linkQuery = MutableStateFlow("")
    private var linkSheetJob: Job? = null

    init {
        // Inline pictures follow the body's tokens (#136); drawings follow their renders.
        viewModelScope.launch {
            _uiState.map { BodyTokens.imageIds(it.body.text) }.distinctUntilChanged()
                .flatMapLatest { ids -> imageRefs.observeInline(ids) }
                .collect { inline -> _uiState.update { it.copy(images = inline.toUi(images)) } }
        }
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
        entryCoverId = entry?.coverImageId
        if (entryId != null && entry == null) {
            _uiState.update { it.copy(isLoading = false, error = EditorError.EntryMissing, isNew = false) }
            return
        }
        val title = draft?.title ?: entry?.title.orEmpty()
        val body = draft?.body ?: entry?.body.orEmpty()
        // The cursor starts at the very end: the last text piece (tokens split the body, #126).
        val pieces = BodyPieces.parse(body)
        val end = (pieces.last() as? BodyPieces.Piece.Text)?.text?.length ?: 0
        _uiState.update {
            it.copy(
                isLoading = false,
                isNew = entry == null,
                title = title,
                body = TextFieldValue(body, TextRange(end)),
                activePiece = pieces.lastIndex,
                experiencedOn = draft?.experiencedOn ?: entry?.experiencedOn ?: it.experiencedOn,
                opensOn = when {
                    draft != null -> draft.opensOn
                    entry != null -> entry.opensOn
                    savedStateHandle.get<Boolean>(ARG_LETTER) == true -> Letter.defaultDate(it.today)
                    else -> null
                },
                hasDraft = draft != null,
                hasCoverImage = entry?.coverImageId != null,
                cover = draft?.cover,
                coverFile = draft?.cover?.let { c -> images.fileFor(c.imageId) },
                details = DetailsUi.of(
                    draft?.details ?: entry?.details ?: it.details.details,
                    draft?.relations?.takeIf { entry == null } ?: it.details.relations,
                    savedEntry = entry != null,
                ),
            )
        }
        observeDetails(entry?.id)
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
            _uiState.update { it.copy(body = TextFieldValue(it.body.text, value.selection), activePiece = index, selectedImage = null) }
            return
        }
        val newBody = BodyPieces.replaceText(s.body.text, index, value.text)
        edit { it.copy(body = TextFieldValue(newBody, value.selection), activePiece = index, selectedImage = null) }
    }

    /**
     * Text piece [index] gained focus with its own cursor at [selection]. Needed because tapping at
     * the end of a piece that wasn't active reports the same cursor the editor already assumed for
     * it, so no change arrives, and images or voice notes went into the previously active piece.
     */
    fun onPieceFocused(index: Int, selection: TextRange) {
        val s = _uiState.value
        val piece = s.pieces.getOrNull(index) as? BodyPieces.Piece.Text ?: return
        val len = piece.text.length
        val sel = TextRange(selection.start.coerceIn(0, len), selection.end.coerceIn(0, len))
        _uiState.update { it.copy(body = TextFieldValue(it.body.text, sel), activePiece = index, selectedImage = null) }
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

    /** A letter can only open on a later day. */
    fun onOpensOnChange(date: LocalDate) {
        if (_uiState.value.letterDate != null && date > _uiState.value.today) edit { it.copy(opensOn = date) }
    }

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
        val result = drafts.save(
            draftId,
            DraftContent(entryId, s.title, s.body.text, s.experiencedOn, s.cover, s.opensOn, s.details.details, s.details.relations.takeIf { entryId == null } ?: NewEntryRelations()),
        )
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
        if (_uiState.value.canSave) openCoverSheet()
    }

    private fun openCoverSheet() {
        _uiState.update { it.copy(showCoverSheet = true, coverIsDrawing = false) }
        viewModelScope.launch {
            val isDrawing = coverImageId()?.let { drawings.byRender(it) } != null
            _uiState.update { it.copy(coverIsDrawing = isDrawing) }
        }
    }

    /** The image "Keep" would keep. */
    private fun coverImageId(): String? = _uiState.value.cover?.imageId ?: entryCoverId

    fun onDismissCoverSheet() = _uiState.update { it.copy(showCoverSheet = false) }

    fun onCoverChosen(choice: CoverChoice) {
        if (!_uiState.value.canSave) return
        autosaveJob?.cancel()
        _uiState.update { it.copy(showCoverSheet = false, isSaving = true) }
        appScope.launch {
            writes.withLock {
                val s = _uiState.value
                val result = saveEntry(
                    SaveRequest(
                        entryId, draftId, s.title.ifBlank { null }, s.body.text, s.experiencedOn, choice, s.cover, s.opensOn,
                        details = s.details.details,
                        relations = s.details.relations.takeIf { entryId == null } ?: NewEntryRelations(),
                    ),
                )
                if (result is SaveEntryResult.Saved) {
                    finished = true
                    dirty = false
                    _uiState.update { it.copy(isSaving = false, savedEntryId = result.entryId, savedLetter = it.letterDate != null, hasDraft = false) }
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
                // Same for inline images and drawings (#139).
                discardInline(BodyTokens.imageIds(_uiState.value.body.text))
            }
            _uiState.update { it.copy(hasDraft = false, closed = true, cover = null, coverFile = null) }
        }
    }

    // --- Incoming images: share sheet, paste, keyboard, "Find on the web" (DECISIONS.md #110-#112) ---

    /**
     * An image pasted, dragged or inserted from the keyboard into the body ([uri] already checked
     * by the UI): an inline image at the cursor (#140), no longer the cover.
     */
    fun onImageReceived(uri: String) = addImages(listOf(uri))

    // --- Inline images (DECISIONS.md #136–#140) ---

    /**
     * Picked (or received) images: each goes through the image pipeline, then all are placed at
     * the cursor, in order, each on its own line. Only as many as the limit allows (#138); the
     * rest are refused with a message.
     */
    fun addImages(uris: List<String>, source: ImageSource = ImageSource.DEVICE) {
        val s = _uiState.value
        if (finished || s.isLoading || uris.isEmpty()) return
        val take = uris.take(s.imagesLeft)
        if (take.size < uris.size) _uiState.update { it.copy(error = EditorError.ImageLimitReached) }
        if (take.isEmpty()) return
        importInline(take.size) { take.map { images.import(it, source) } }
    }

    /** Runs [run] (imports) on the application scope, then inserts what succeeded at the cursor. */
    private fun importInline(count: Int, failure: EditorError? = null, run: suspend () -> List<ImportImageResult>) {
        _uiState.update { it.copy(addingInline = it.addingInline + count) }
        appScope.launch {
            val results = try {
                run()
            } finally {
                _uiState.update { it.copy(addingInline = (it.addingInline - count).coerceAtLeast(0)) }
            }
            writes.withLock {
                val ok = results.filterIsInstance<ImportImageResult.Success>().map { it.image.id }
                results.firstOrNull { it !is ImportImageResult.Success }?.let { failed -> _uiState.update { it.copy(error = failure ?: failed.toEditorError()) } }
                if (finished) {
                    ok.forEach { discardImage(it) }
                    return@withLock
                }
                // The body may have changed while importing: check the limit again.
                val room = _uiState.value.imagesLeft
                ok.drop(room).forEach { discardImage(it) }
                val placed = ok.take(room)
                if (placed.size < ok.size) _uiState.update { it.copy(error = EditorError.ImageLimitReached) }
                if (placed.isEmpty()) return@withLock
                insertTokensLocked(placed.map { ImageToken(it) })
            }
        }
    }

    /** Call with [writes] held: places [tokens] at the cursor and stores the draft. */
    private suspend fun insertTokensLocked(tokens: List<ImageToken>) {
        _uiState.update { s ->
            val (newBody, after) = BodyPieces.insertImages(s.body.text, s.activePiece, s.body.selection.start, tokens)
            s.copy(body = TextFieldValue(newBody, TextRange(0)), activePiece = after, selectedImage = null)
        }
        dirty = true
        persistLocked()
    }

    /** Tap on an inline image: shows its chip row (tap again or elsewhere to hide). */
    fun selectImage(index: Int?) = _uiState.update { s ->
        s.copy(selectedImage = index?.takeIf { s.pieces.getOrNull(it) is BodyPieces.Piece.Image && it != s.selectedImage })
    }

    private fun tokenAt(index: Int): ImageToken? = (_uiState.value.pieces.getOrNull(index) as? BodyPieces.Piece.Image)?.token

    fun setImageLayout(index: Int, layout: ImageLayout) {
        val token = tokenAt(index) ?: return
        edit { it.copy(body = TextFieldValue(BodyPieces.replaceImage(it.body.text, index, token.copy(layout = layout)), TextRange(0))) }
    }

    fun setImageCaption(index: Int, caption: String?) {
        val token = tokenAt(index) ?: return
        edit { it.copy(body = TextFieldValue(BodyPieces.replaceImage(it.body.text, index, token.copy(caption = BodyTokens.cleanCaption(caption))), TextRange(0))) }
    }

    fun moveImage(index: Int, up: Boolean) {
        val s = _uiState.value
        val (newBody, newIndex) = BodyPieces.moveImage(s.body.text, index, up) ?: return
        edit { it.copy(body = TextFieldValue(newBody, TextRange(0)), activePiece = 0, selectedImage = newIndex) }
    }

    /** Remove (asked first): out of the body, and its files go if nothing else uses them. */
    fun removeImage(index: Int) {
        val token = tokenAt(index) ?: return
        if (finished) return
        autosaveJob?.cancel()
        _uiState.update { it.copy(body = TextFieldValue(BodyPieces.removeImageAt(it.body.text, index), TextRange(0)), activePiece = 0, selectedImage = null) }
        dirty = true
        appScope.launch {
            writes.withLock {
                persistLocked()
                // Still in the saved entry? Then it stays until that entry is saved without it.
                discardInline(listOf(token.id))
            }
        }
    }

    // --- Camera (DECISIONS.md #141) ---

    /** This editor was rebuilt while the camera app was open: the cursor comes from saved state. */
    private val restoredDuringCapture = savedStateHandle.get<String>(KEY_CAPTURE) != null

    /**
     * Before the camera app opens: stores the draft (Android may kill us behind the camera app) and
     * makes the temp file. Returns the URI to hand to the camera app, or null with an error shown.
     */
    suspend fun prepareCapture(target: CaptureTarget): String? {
        if (finished || _uiState.value.isLoading) return null
        if (target == CaptureTarget.Inline && _uiState.value.imagesLeft == 0) {
            _uiState.update { it.copy(error = EditorError.ImageLimitReached) }
            return null
        }
        autosaveJob?.cancel()
        appScope.launch { writes.withLock { persistLocked() } }.join()
        val capture = try {
            camera.newCapture()
        } catch (e: IOException) {
            _uiState.update { it.copy(error = EditorError.CameraFailed) }
            return null
        }
        val s = _uiState.value
        savedStateHandle[ARG_DRAFT_ID] = draftId
        savedStateHandle[KEY_CAPTURE] = capture.name
        savedStateHandle[KEY_CAPTURE_TARGET] = target.name
        savedStateHandle[KEY_CAPTURE_PIECE] = s.activePiece
        savedStateHandle[KEY_CAPTURE_CURSOR] = s.body.selection.start
        return capture.uri
    }

    /** The camera app closed. The temp file is deleted in every outcome; a cancel says nothing. */
    fun onCaptureResult(taken: Boolean) {
        val name = savedStateHandle.remove<String>(KEY_CAPTURE) ?: return
        val target = savedStateHandle.remove<String>(KEY_CAPTURE_TARGET)
        val piece = savedStateHandle.remove<Int>(KEY_CAPTURE_PIECE)
        val cursor = savedStateHandle.remove<Int>(KEY_CAPTURE_CURSOR)
        val file = camera.fileFor(name)
        if (!taken) {
            appScope.launch { camera.delete(name) }
            return
        }
        val run: suspend () -> ImportImageResult = {
            try {
                if (file.length() == 0L) ImportImageResult.Failed(IOException("the camera wrote nothing")) else images.importFile(file, ImageSource.CAMERA)
            } finally {
                camera.delete(name)
            }
        }
        viewModelScope.launch {
            // After process death the result can arrive before the draft is read back.
            _uiState.first { !it.isLoading }
            if (target == CaptureTarget.Cover.name) {
                importWith(failure = EditorError.CameraFailed, then = { onCoverChosen(CoverChoice.Keep) }, run = run)
            } else {
                if (restoredDuringCapture && piece != null && cursor != null) onPieceFocused(piece, TextRange(cursor))
                importInline(1, EditorError.CameraFailed) { listOf(run()) }
            }
        }
    }

    /** No camera app answered after all: nothing was taken. */
    fun onCameraUnavailable() {
        onCaptureResult(taken = false)
        _uiState.update { it.copy(error = EditorError.CameraUnavailable) }
    }

    // --- Drawing (DECISIONS.md #142, #143, #150) ---

    private sealed interface DrawPlace {
        data object Inline : DrawPlace
        data class Replace(val index: Int) : DrawPlace
        data object Cover : DrawPlace
    }

    /** Where the open drawing goes, and how things were before it. */
    private data class DrawVisit(val place: DrawPlace, val body: TextFieldValue, val activePiece: Int, val cover: DraftCover?, val coverFile: File?)

    private var visit: DrawVisit? = null

    /** Draw on a blank page: 3:4 Paper, or Night when the app is dark. */
    fun drawBlank(night: Boolean) {
        if (_uiState.value.imagesLeft == 0) {
            _uiState.update { it.copy(error = EditorError.ImageLimitReached) }
            return
        }
        openDrawing(DrawPlace.Inline, DrawingSession(ids.newId(), isNew = true, if (night) DrawPage.Night else DrawPage.Paper, DrawLimits.BLANK_ASPECT))
    }

    /** Draw on the inline photo at piece [index], or edit the drawing there. */
    fun drawOn(index: Int) {
        val token = tokenAt(index) ?: return
        viewModelScope.launch { sessionFor(token.id, drawings.get(token.id))?.let { openDrawing(DrawPlace.Replace(index), it) } }
    }

    /** "Draw on it" / "Edit drawing" in the cover sheet. */
    fun drawOnCover() {
        val imageId = coverImageId() ?: return
        viewModelScope.launch { sessionFor(imageId, drawings.byRender(imageId))?.let { openDrawing(DrawPlace.Cover, it) } }
    }

    /** A new drawing over photo [imageId], or a visit to [existing]. Null if the photo is gone. */
    private suspend fun sessionFor(imageId: String, existing: DrawingRef?): DrawingSession? {
        if (existing != null) {
            val base = existing.baseImageId
            return DrawingSession(existing.id, isNew = false, DrawPage.Image, existing.aspectRatio, base, base?.let(images::fileFor))
        }
        val photo = imageRefs.get(imageId)?.takeIf { it.width > 0 && it.height > 0 } ?: return null
        return DrawingSession(ids.newId(), isNew = true, DrawPage.Image, photo.width.toFloat() / photo.height, imageId, images.fileFor(imageId))
    }

    private fun openDrawing(place: DrawPlace, session: DrawingSession) {
        val s = _uiState.value
        if (finished || s.isLoading || s.drawing != null) return
        flush()
        visit = DrawVisit(place, s.body, s.activePiece, s.cover, s.coverFile)
        _uiState.update { it.copy(drawing = session, selectedImage = null, showCoverSheet = false) }
    }

    override suspend fun drawingSaved(session: DrawingSession, saved: SavedDrawing) {
        writes.withLock {
            val place = visit?.place
            if (finished || place == null) {
                discardInline(listOf(saved.id))
                return
            }
            when (place) {
                // Stored again: the token already names the drawing, and its new render shows by itself.
                DrawPlace.Inline -> if (saved.id !in BodyTokens.imageIds(_uiState.value.body.text)) insertTokensLocked(listOf(ImageToken(saved.id)))
                is DrawPlace.Replace -> replaceTokenIdLocked(place.index, saved.id)
                DrawPlace.Cover -> setCoverLocked(DraftCover(saved.renderImageId, saved.accentColor))
            }
        }
    }

    override suspend fun drawingWithdrawn(session: DrawingSession) {
        writes.withLock {
            val before = visit ?: return
            _uiState.update { it.copy(body = before.body, activePiece = before.activePiece, cover = before.cover, coverFile = before.coverFile) }
            dirty = true
            persistLocked()
            discardInline(listOf(session.id))
        }
    }

    override fun drawingClosed(session: DrawingSession) {
        val place = visit?.place
        visit = null
        _uiState.update { it.copy(drawing = null) }
        // Drawing on the cover started in the cover sheet: go back there to keep it.
        if (place == DrawPlace.Cover && _uiState.value.canSave) openCoverSheet()
    }

    /** "Remove drawing" (asked first): the photo underneath goes back in its place. */
    fun removeDrawing(index: Int) {
        val token = tokenAt(index) ?: return
        appScope.launch {
            writes.withLock {
                val base = drawings.get(token.id)?.baseImageId ?: return@withLock
                replaceTokenIdLocked(index, base)
                discardInline(listOf(token.id))
            }
        }
    }

    fun removeCoverDrawing() {
        val imageId = coverImageId() ?: return
        appScope.launch {
            writes.withLock {
                val drawing = drawings.byRender(imageId) ?: return@withLock
                val base = drawing.baseImageId ?: return@withLock
                setCoverLocked(DraftCover(base, images.accentOf(base)))
                _uiState.update { it.copy(coverIsDrawing = false) }
                discardInline(listOf(drawing.id))
            }
        }
    }

    /** Call with [writes] held: the picture at piece [index] becomes [id], keeping layout and caption. */
    private suspend fun replaceTokenIdLocked(index: Int, id: String) {
        val token = tokenAt(index) ?: return
        if (token.id == id) return
        _uiState.update { it.copy(body = TextFieldValue(BodyPieces.replaceImage(it.body.text, index, token.copy(id = id)), TextRange(0))) }
        dirty = true
        persistLocked()
    }

    /** Call with [writes] held. */
    private suspend fun setCoverLocked(cover: DraftCover) {
        _uiState.update { it.copy(cover = cover, coverFile = images.fileFor(cover.imageId)) }
        dirty = true
        persistLocked()
    }

    private suspend fun discardInline(tokenIds: Collection<String>) {
        val removed = imageRefs.removeUnusedInline(tokenIds)
        images.delete(removed.imageIds)
        drawingFiles.delete(removed.drawingIds)
    }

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
    private fun importWith(failure: EditorError? = null, then: () -> Unit = {}, run: suspend () -> ImportImageResult) {
        _uiState.update { it.copy(isAddingImage = true) }
        appScope.launch {
            val result = run()
            writes.withLock {
                if (result !is ImportImageResult.Success) {
                    _uiState.update { it.copy(isAddingImage = false, error = failure ?: result.toEditorError()) }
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
                then()
            }
        }
    }

    private suspend fun discardImage(imageId: String) {
        // Also takes a drawing with it when [imageId] is its render (#142).
        discardInline(listOf(imageId))
    }

    // --- Details row (DECISIONS.md #166–#177) ---

    /**
     * After load: own words for suggestions; for a saved entry its thread and Comfort pile
     * membership (they act at once, #175); for a new one the entry its draft will link to.
     */
    private fun observeDetails(savedId: String?) {
        viewModelScope.launch {
            entries.observeOwnStampWords().collect { words -> _uiState.update { it.copy(details = it.details.withOwnWords(words)) } }
        }
        viewModelScope.launch {
            diaries.diaries().collect { list ->
                val choices = list.map { DiaryChoiceUi(it.id, it.name, it.hidden) }
                _uiState.update { it.copy(details = it.details.copy(diaries = choices)) }
            }
        }
        if (savedId != null) {
            viewModelScope.launch {
                entries.observeThread(savedId).collect { thread ->
                    threadIds = thread.mapTo(HashSet()) { it.id }
                    val linked = neighbourIn(thread, savedId)?.let { linkedUi(it, thread.size) }
                    _uiState.update { it.copy(details = it.details.copy(linked = linked)) }
                }
            }
            viewModelScope.launch {
                folders.observeInComfortPile(savedId).collect { inPile -> _uiState.update { it.copy(details = it.details.copy(inComfortPile = inPile)) } }
            }
        } else {
            pendingLink.value = _uiState.value.details.relations.linkToEntryId
            viewModelScope.launch {
                pendingLink.flatMapLatest { target ->
                    if (target == null) flowOf(null to emptyList()) else combine(entries.observeEntry(target), entries.observeThread(target)) { e, t -> e to t }
                }.collect { (target, thread) ->
                    threadIds = thread.mapTo(HashSet()) { it.id } + listOfNotNull(target?.id)
                    val linked = target?.let { e ->
                        LinkedEntryUi(e.id, EntryText.displayTitle(e.title, e.bodyPlain), images.coverFor(e), thread.size.coerceAtLeast(1) + 1)
                    }
                    // A target deleted meanwhile: the draft's link is cleared by its foreign key, and here.
                    _uiState.update { s ->
                        val relations = if (target == null && pendingLink.value != null) s.details.relations.copy(linkToEntryId = null) else s.details.relations
                        s.copy(details = s.details.copy(linked = linked, relations = relations))
                    }
                }
            }
        }
    }

    /** The entry shown as "linked": the one just before this entry in its thread, else the one after. */
    private fun neighbourIn(thread: List<ThreadEntry>, id: String): ThreadEntry? {
        val at = thread.indexOfFirst { it.id == id }
        if (at < 0 || thread.size < 2) return null
        return thread.getOrNull(at - 1) ?: thread.getOrNull(at + 1)
    }

    private fun linkedUi(e: ThreadEntry, size: Int) = LinkedEntryUi(e.id, EntryText.displayTitle(e.title, e.bodyPrefix), images.coverFor(e), size)

    /** Applies a Details change: autosaves when a mark or a pending relation changed. */
    private fun editDetails(change: (DetailsUi) -> DetailsUi) {
        val before = _uiState.value.details
        val after = change(before)
        if (after.details != before.details || after.relations != before.relations) {
            edit { it.copy(details = change(it.details)) }
        } else {
            _uiState.update { it.copy(details = change(it.details)) }
        }
    }

    fun onToggleDetails() = _uiState.update { it.copy(details = it.details.copy(expanded = !it.details.expanded)) }

    fun onToggleStamp(stamp: Stamp) = editDetails { it.toggle(stamp) }

    fun onOwnWordChange(text: String) = _uiState.update { it.copy(details = it.details.withOwnWord(text)) }

    fun onAddOwnWord() = editDetails { it.addOwnWord() }

    fun onAddSuggestion(word: String) = editDetails { it.addSuggestion(word) }

    fun onExperienceChange(experience: Experience?) = editDetails { it.withExperience(experience) }

    fun onUnfinishedChange(on: Boolean) = editDetails { it.withUnfinished(on) }

    fun onDiaryChange(id: String?) = editDetails { it.withDiary(id) }

    fun onMomentTimeChange(text: String) = editDetails { it.withMomentText(text) }

    fun onMomentNoteChange(text: String) = editDetails { it.withMomentNote(text) }

    /** In Comfort pile: at once for a saved entry; on the draft for a new one (#175). */
    fun onComfortPileChange(on: Boolean) {
        if (finished || _uiState.value.isLoading) return
        val saved = entryId
        if (saved == null) {
            editDetails { it.copy(inComfortPile = on, relations = it.relations.copy(inComfortPile = on)) }
            return
        }
        _uiState.update { it.copy(details = it.details.copy(inComfortPile = on)) }
        appScope.launch { folders.setInComfortPile(saved, on) }
    }

    fun onOpenLinkSheet() {
        if (finished || _uiState.value.isLoading) return
        linkQuery.value = ""
        _uiState.update { it.copy(details = it.details.copy(linkSheet = LinkSheetUi())) }
        linkSheetJob?.cancel()
        linkSheetJob = viewModelScope.launch {
            linkQuery.flatMapLatest { query ->
                if (query.isBlank()) {
                    entries.observeEntries(EntrySort.EXPERIENCED_ON).map { list ->
                        list.asSequence().filter { offered(it.id) }.take(LINK_RECENT).map { e ->
                            LinkRowUi(e.id, EntryText.displayTitle(e.title, e.bodyPlain), e.experiencedOn, images.coverFor(e))
                        }.toList()
                    }
                } else {
                    // Waiting letters are never offered (#176 e); search marks them with opensOn.
                    entries.searchTitles(query).map { list ->
                        list.filter { it.opensOn == null && offered(it.id) }.map { r ->
                            LinkRowUi(r.id, EntryText.displayTitle(r.title, r.bodyPrefix), r.experiencedOn, images.coverFor(r))
                        }
                    }
                }.map { rows -> query to rows }
            }.collect { (query, rows) ->
                _uiState.update { s -> s.copy(details = s.details.copy(linkSheet = s.details.linkSheet?.copy(rows = rows, loaded = true)?.takeIf { it.query == query } ?: s.details.linkSheet)) }
            }
        }
    }

    /** Neither this entry nor its thread (#167). */
    private fun offered(id: String): Boolean = id != entryId && id !in threadIds

    fun onLinkQueryChange(query: String) {
        _uiState.update { it.copy(details = it.details.copy(linkSheet = it.details.linkSheet?.copy(query = query))) }
        linkQuery.value = query
    }

    fun onCloseLinkSheet() {
        linkSheetJob?.cancel()
        linkSheetJob = null
        _uiState.update { it.copy(details = it.details.copy(linkSheet = null)) }
    }

    /** A row of the link sheet: links and closes. */
    fun onLinkTo(targetId: String) {
        onCloseLinkSheet()
        if (finished || _uiState.value.isLoading) return
        val saved = entryId
        if (saved == null) {
            pendingLink.value = targetId
            editDetails { it.copy(relations = it.relations.copy(linkToEntryId = targetId)) }
        } else {
            appScope.launch { entries.link(saved, targetId) }
        }
    }

    fun onUnlink() {
        if (finished || _uiState.value.isLoading) return
        val saved = entryId
        if (saved == null) {
            pendingLink.value = null
            editDetails { it.copy(relations = it.relations.copy(linkToEntryId = null), linked = null) }
        } else {
            appScope.launch { entries.unlink(saved) }
        }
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
        const val ARG_LETTER = "letter"
        private const val KEY_EDITOR = "editorKey"
        private const val KEY_CAPTURE = "capture"
        private const val KEY_CAPTURE_TARGET = "captureTarget"
        private const val KEY_CAPTURE_PIECE = "capturePiece"
        private const val KEY_CAPTURE_CURSOR = "captureCursor"
        private const val KEY_AWAITING_WEB = "awaitingWeb"
        const val AUTOSAVE_DELAY_MS = 800L

        /** The link sheet's recent entries (#167). */
        private const val LINK_RECENT = 10
    }
}
