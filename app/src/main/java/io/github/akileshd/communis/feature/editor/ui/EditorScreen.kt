package io.github.akileshd.communis.feature.editor.ui

import android.Manifest
import android.app.SearchManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.TextRange
import io.github.akileshd.communis.domain.text.BodyPieces
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.feature.voice.domain.MicAction
import io.github.akileshd.communis.feature.voice.ui.DeleteVoiceDialog
import io.github.akileshd.communis.feature.voice.ui.RecordingSheet
import io.github.akileshd.communis.feature.voice.ui.VoiceActions
import io.github.akileshd.communis.feature.voice.ui.VoiceBlock
import io.github.akileshd.communis.feature.voice.ui.VoiceError
import io.github.akileshd.communis.feature.voice.ui.VoiceUiState
import io.github.akileshd.communis.feature.voice.ui.VoiceViewModel
import kotlinx.coroutines.launch
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.common.LocalOwnScreens
import io.github.akileshd.communis.core.common.rememberOwnScreenLauncher
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.component.coverFrame
import io.github.akileshd.communis.core.designsystem.component.rememberDateFormatter
import io.github.akileshd.communis.core.designsystem.cover.CoverPalettes
import io.github.akileshd.communis.core.designsystem.cover.CoverTitle
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.core.designsystem.cover.EntryCover
import io.github.akileshd.communis.feature.share.ShareIntentRules
import io.github.akileshd.communis.feature.editor.domain.CoverChoice
import io.github.akileshd.communis.domain.model.ImageLimit
import io.github.akileshd.communis.feature.drawing.ui.DrawingRoute
import io.github.akileshd.communis.feature.drawing.ui.DrawingViewModel
import io.github.akileshd.communis.feature.editor.images.AddImageSheet
import io.github.akileshd.communis.feature.editor.images.ConfirmDialog
import io.github.akileshd.communis.feature.editor.images.AddingImagesLine
import io.github.akileshd.communis.feature.editor.images.EditorImage
import io.github.akileshd.communis.feature.editor.images.EditorImageActions
import io.github.akileshd.communis.feature.editor.images.editorPlacements
import io.github.akileshd.communis.feature.editor.images.groupedTail
import io.github.akileshd.communis.feature.editor.details.DetailsActions
import io.github.akileshd.communis.feature.editor.details.DetailsRow
import io.github.akileshd.communis.feature.editor.details.LinkSheet
import io.github.akileshd.communis.feature.editor.details.previewFrieren
import androidx.compose.ui.platform.LocalDensity
import androidx.core.net.toUri
import java.time.LocalDate

@Composable
fun EditorRoute(
    onClose: () -> Unit,
    onSaved: (String) -> Unit,
    viewModel: EditorViewModel = hiltViewModel(),
    voice: VoiceViewModel = hiltViewModel(),
    drawing: DrawingViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val voiceState by voice.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.flush()
        // Stop and keep (#122): the note is placed when it has been stored.
        voice.onBackground()
    }
    LaunchedEffect(state.body.text) { voice.setBodyVoiceIds(BodyTokens.voiceIds(state.body.text)) }
    LaunchedEffect(voiceState.committedAudioId) {
        voiceState.committedAudioId?.let { id ->
            viewModel.insertVoice(id)
            voice.onCommittedConsumed()
        }
    }
    val scope = rememberCoroutineScope()
    val micPrompt = rememberOwnScreenLauncher(ActivityResultContracts.RequestPermission()) { granted ->
        voice.onPermissionResult(granted)
    }
    LaunchedEffect(state.savedEntryId, state.closed) {
        state.savedEntryId?.let { id ->
            val letter = state.savedLetter
            viewModel.onNavigated()
            // A letter is sealed: back to where it was written, not into it (#160).
            if (letter) onClose() else onSaved(id)
        }
        if (state.closed) {
            viewModel.onNavigated()
            onClose()
        }
    }
    val picker = rememberOwnScreenLauncher(ActivityResultContracts.PickVisualMedia()) { uri ->
        // Null = the user backed out of the picker; the sheet is simply closed.
        uri?.let { viewModel.onCoverChosen(CoverChoice.Picked(it.toString())) }
    }
    // Inline images (#136, #138): multi-select up to what's left (the multi picker needs at least 2).
    val pickOne = rememberOwnScreenLauncher(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.addImages(listOf(it.toString())) }
    }
    val pickMany = rememberOwnScreenLauncher(
        ActivityResultContracts.PickMultipleVisualMedia(state.imagesLeft.coerceAtLeast(2)),
    ) { uris -> viewModel.addImages(uris.map { it.toString() }) }
    val context = LocalContext.current
    val ownScreens = LocalOwnScreens.current
    // Camera (#141): the system camera app writes into our one temp folder; hidden when there is none.
    val canCamera = remember(context) { TakePhoto.isAvailable(context) }
    val takePhoto = rememberOwnScreenLauncher(remember { TakePhoto() }) { taken -> viewModel.onCaptureResult(taken) }
    val openCamera: (CaptureTarget) -> Unit = { target ->
        scope.launch {
            val uri = viewModel.prepareCapture(target) ?: return@launch
            try {
                takePhoto.launch(uri.toUri())
            } catch (e: ActivityNotFoundException) {
                viewModel.onCameraUnavailable()
            }
        }
    }
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
    // Only the clip *description* is read to decide whether to offer Paste (no paste toast).
    val canPaste = remember(state.showCoverSheet) {
        state.showCoverSheet && clipboard?.primaryClipDescription?.hasMimeType("image/*") == true
    }
    var webUnavailable by rememberSaveable { mutableStateOf(false) }
    val isDark = CommunisTheme.palette.isDark
    // The drawing screen covers the editor, which keeps its scroll position meanwhile (#142).
    val holder = rememberSaveableStateHolder()
    state.drawing?.let { session ->
        DrawingRoute(session, host = viewModel, viewModel = drawing)
        return
    }
    holder.SaveableStateProvider(EDITOR_STATE) { EditorScreen(
        state = state,
        onClose = {
            viewModel.flush()
            onClose()
        },
        onTitleChange = viewModel::onTitleChange,
        onBodyChange = viewModel::onBodyChange,
        onDateChange = viewModel::onDateChange,
        onOpensOnChange = viewModel::onOpensOnChange,
        onFormat = viewModel::onFormat,
        onSave = viewModel::onSaveClick,
        onDismissCoverSheet = viewModel::onDismissCoverSheet,
        onPickFromDevice = {
            viewModel.onDismissCoverSheet()
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onCoverChosen = viewModel::onCoverChosen,
        onDiscardDraft = viewModel::onDiscardDraft,
        onErrorShown = viewModel::onErrorShown,
        canPaste = canPaste,
        onPaste = {
            viewModel.onDismissCoverSheet()
            // The clip data itself is read only now, on the user's tap.
            val uri = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            if (uri != null && ShareIntentRules.acceptsUri(ShareIntentRules.UriParts(uri.toString(), uri.scheme, uri.authority), context.packageName)) {
                viewModel.onCoverChosen(CoverChoice.Picked(uri.toString()))
            } else {
                viewModel.onPasteUnavailable()
            }
        },
        canFindOnWeb = !webUnavailable,
        onFindOnWeb = {
            viewModel.onDismissCoverSheet()
            viewModel.onWebSearchLaunched()
            try {
                context.startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, state.webQuery))
            } catch (e: ActivityNotFoundException) {
                webUnavailable = true
                viewModel.onWebSearchUnavailable()
            }
        },
        onImageReceived = viewModel::onImageReceived,
        onPickImages = {
            val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            if (state.imagesLeft == 1) pickOne.launch(request) else if (state.imagesLeft > 1) pickMany.launch(request)
        },
        clipboardHasImage = { clipboard?.primaryClipDescription?.hasMimeType("image/*") == true },
        onPasteInline = {
            // The clip data itself is read only now, on the user's tap.
            val uri = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            if (uri != null && ShareIntentRules.acceptsUri(ShareIntentRules.UriParts(uri.toString(), uri.scheme, uri.authority), context.packageName)) {
                viewModel.onImageReceived(uri.toString())
            } else {
                viewModel.onPasteUnavailable()
            }
        },
        canDraw = true,
        onDrawBlank = { viewModel.drawBlank(night = isDark) },
        onDrawOnCover = viewModel::drawOnCover,
        onRemoveCoverDrawing = viewModel::removeCoverDrawing,
        canCamera = canCamera,
        onCamera = { openCamera(CaptureTarget.Inline) },
        onTakeCoverPhoto = {
            viewModel.onDismissCoverSheet()
            openCamera(CaptureTarget.Cover)
        },
        imageActions = EditorImageActions(
            select = viewModel::selectImage,
            setLayout = viewModel::setImageLayout,
            setCaption = viewModel::setImageCaption,
            draw = viewModel::drawOn,
            removeDrawing = viewModel::removeDrawing,
            move = viewModel::moveImage,
            remove = viewModel::removeImage,
        ),
        onPieceChange = viewModel::onPieceChange,
        onPieceFocused = viewModel::onPieceFocused,
        onCancelAudioImport = viewModel::cancelAudioImport,
        voice = voiceState,
        voiceActions = VoiceActions.of(
            voice,
            micTap = {
                scope.launch {
                    // First tap ever: the system prompt, once (#122).
                    if (voice.onMicTapped() == MicAction.Ask) micPrompt.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            openAppSettings = {
                voice.onMicDeniedDismissed()
                ownScreens.opening()
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            },
            removeVoice = viewModel::removeVoice,
        ),
        detailsActions = remember(viewModel) {
            DetailsActions(
                toggleExpanded = viewModel::onToggleDetails,
                diaryChange = viewModel::onDiaryChange,
                toggleStamp = viewModel::onToggleStamp,
                ownWordChange = viewModel::onOwnWordChange,
                addOwnWord = viewModel::onAddOwnWord,
                addSuggestion = viewModel::onAddSuggestion,
                experienceChange = viewModel::onExperienceChange,
                unfinishedChange = viewModel::onUnfinishedChange,
                momentTimeChange = viewModel::onMomentTimeChange,
                momentNoteChange = viewModel::onMomentNoteChange,
                openLinkSheet = viewModel::onOpenLinkSheet,
                unlink = viewModel::onUnlink,
                comfortPileChange = viewModel::onComfortPileChange,
                linkQueryChange = viewModel::onLinkQueryChange,
                linkTo = viewModel::onLinkTo,
                closeLinkSheet = viewModel::onCloseLinkSheet,
            )
        },
    ) }
}

private const val EDITOR_STATE = "editor"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    state: EditorUiState,
    onClose: () -> Unit,
    onTitleChange: (String) -> Unit,
    onBodyChange: (TextFieldValue) -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onFormat: (FormatAction) -> Unit,
    onSave: () -> Unit,
    onDismissCoverSheet: () -> Unit,
    onPickFromDevice: () -> Unit,
    onCoverChosen: (CoverChoice) -> Unit,
    onDiscardDraft: () -> Unit,
    onErrorShown: () -> Unit,
    modifier: Modifier = Modifier,
    canPaste: Boolean = false,
    onPaste: () -> Unit = {},
    canFindOnWeb: Boolean = true,
    onFindOnWeb: () -> Unit = {},
    onImageReceived: (String) -> Unit = {},
    onOpensOnChange: (LocalDate) -> Unit = {},
    onPickImages: () -> Unit = {},
    clipboardHasImage: () -> Boolean = { false },
    onPasteInline: () -> Unit = {},
    canCamera: Boolean = false,
    onCamera: () -> Unit = {},
    onTakeCoverPhoto: () -> Unit = {},
    canDraw: Boolean = false,
    onDrawBlank: () -> Unit = {},
    onDrawOnCover: () -> Unit = {},
    onRemoveCoverDrawing: () -> Unit = {},
    imageActions: EditorImageActions = EditorImageActions(),
    onPieceChange: (Int, TextFieldValue) -> Unit = { i, v -> if (i == 0) onBodyChange(v) },
    onPieceFocused: (Int, TextRange) -> Unit = { _, _ -> },
    onCancelAudioImport: () -> Unit = {},
    voice: VoiceUiState = VoiceUiState(),
    voiceActions: VoiceActions = VoiceActions(),
    detailsActions: DetailsActions = DetailsActions(),
) {
    val spacing = CommunisTheme.spacing
    val ownPackage = LocalContext.current.packageName
    val colors = CommunisTheme.colors
    val focusedPieces = remember { mutableStateMapOf<Int, Boolean>() }
    val bodyFocused by remember { derivedStateOf { focusedPieces.values.any { it } } }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showOpensOnPicker by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val errorText = state.error?.let {
        it.messageRes()?.let { res -> stringResource(res) } ?: pluralStringResource(R.plurals.image_limit_reached, ImageLimit.PER_ENTRY, ImageLimit.PER_ENTRY)
    }
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbar.showSnackbar(errorText)
            onErrorShown()
        }
    }
    val voiceError = voice.error?.let { stringResource(it.messageRes()) }
    LaunchedEffect(voiceError) {
        if (voiceError != null) {
            snackbar.showSnackbar(voiceError)
            voiceActions.errorShown()
        }
    }
    var confirmRemoveVoice by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddImage by rememberSaveable { mutableStateOf(false) }
    var confirmRemoveCoverDrawing by rememberSaveable { mutableStateOf(false) }
    val fontScale = LocalDensity.current.fontScale

    Box(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CommunisTheme.sizes.touchTarget + spacing.xs)
                    .padding(horizontal = spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = CommunisIcons.Close,
                        contentDescription = stringResource(R.string.editor_close),
                        modifier = Modifier.size(CommunisTheme.sizes.icon),
                    )
                }
                Spacer(Modifier.weight(1f))
                if (state.hasDraft) {
                    TextButton(onClick = { confirmDiscard = true }) {
                        Text(stringResource(R.string.editor_discard), style = CommunisTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    }
                }
                Surface(
                    onClick = onSave,
                    enabled = state.canSave,
                    shape = CommunisTheme.shapes.small,
                    color = if (state.canSave) colors.primary else colors.surfaceVariant,
                    contentColor = if (state.canSave) colors.onPrimary else colors.outline,
                    modifier = Modifier.height(CommunisTheme.sizes.touchTarget - spacing.xs),
                ) {
                    Box(Modifier.padding(horizontal = spacing.md), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(if (state.isSaving) R.string.cover_saving else R.string.editor_save),
                            style = CommunisTheme.typography.labelLarge,
                        )
                    }
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.lg),
            ) {
                Spacer(Modifier.height(spacing.md))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DateChip(stringResource(R.string.editor_experienced_on, rememberDateFormatter().format(state.experiencedOn)), CommunisIcons.Calendar, onClick = { showDatePicker = true })
                    Spacer(Modifier.weight(1f))
                    PendingCover(state.coverFile, state.isAddingImage)
                }
                state.letterDate?.let { date ->
                    Spacer(Modifier.height(spacing.xs))
                    DateChip(stringResource(R.string.letter_opens_on, rememberDateFormatter().format(date)), CommunisIcons.Letter, onClick = { showOpensOnPicker = true })
                }
                // Details (#172): one collapsed line under the date chips; expands in place.
                if (!state.isLoading) {
                    Spacer(Modifier.height(spacing.xs))
                    DetailsRow(state.details, detailsActions)
                }
                state.audioImportProgress?.let { p -> AudioImportRow(p, onCancelAudioImport) }
                if (state.addingInline > 0) AddingImagesLine()
                Spacer(Modifier.height(spacing.lg))
                BasicTextField(
                    value = state.title,
                    onValueChange = onTitleChange,
                    textStyle = CommunisTheme.type.entryTitle.copy(color = colors.onBackground),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        Box {
                            if (state.title.isEmpty()) {
                                Text(
                                    stringResource(if (state.letterDate != null) R.string.letter_title_hint else R.string.editor_title_hint),
                                    style = CommunisTheme.type.entryTitle,
                                    color = colors.outline,
                                )
                            }
                            inner()
                        }
                    },
                )
                Spacer(Modifier.height(spacing.md))
                // The body as text pieces with voice blocks between them (#126).
                val pieces = state.pieces
                val placements = remember(pieces, state.images, fontScale) { editorPlacements(pieces, state.images, fontScale) }
                val grouped = remember(placements) { groupedTail(placements) }
                pieces.forEachIndexed { index, piece ->
                    if (index in grouped) return@forEachIndexed
                    key(index) {
                        when (piece) {
                            is BodyPieces.Piece.Text -> {
                                val active = index == state.activePiece
                                val len = piece.text.length
                                val selection = if (active) {
                                    TextRange(state.body.selection.start.coerceIn(0, len), state.body.selection.end.coerceIn(0, len))
                                } else {
                                    TextRange(len)
                                }
                                val last = index == pieces.lastIndex
                                BodyField(
                                    value = TextFieldValue(piece.text, selection),
                                    onValueChange = { onPieceChange(index, it) },
                                    onFocused = { sel -> onPieceFocused(index, sel) },
                                    onImage = onImageReceived,
                                    ownPackage = ownPackage,
                                    textStyle = CommunisTheme.type.body.copy(color = CommunisTheme.palette.reading),
                                    cursorBrush = SolidColor(colors.primary),
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = if (pieces.size == 1) CommunisTheme.sizes.touchTarget * 4 else if (last) CommunisTheme.sizes.touchTarget * 2 else CommunisTheme.sizes.touchTarget)
                                        .onFocusChanged { focusedPieces[index] = it.isFocused },
                                    placeholder = {
                                        if (pieces.size == 1) {
                                            Text(
                                                stringResource(R.string.editor_body_hint),
                                                style = CommunisTheme.type.body,
                                                color = colors.outline,
                                            )
                                        }
                                    },
                                )
                            }
                            is BodyPieces.Piece.Voice -> voice.notes[piece.id]?.let { note ->
                                val p = voice.playback
                                val mine = p.audioId == piece.id
                                VoiceBlock(
                                    note = note,
                                    isPlaying = mine && p.playing,
                                    positionMs = if (mine) p.positionMs else 0,
                                    onTogglePlay = { voiceActions.togglePlay(piece.id) },
                                    onSeek = { voiceActions.seek(piece.id, it) },
                                    onRenameMarker = voiceActions.renameMarker,
                                    onDeleteMarker = voiceActions.deleteMarker,
                                    onMark = { voiceActions.markAtPlayback(piece.id) },
                                    onLongPress = { confirmRemoveVoice = piece.id },
                                    unavailable = mine && p.error,
                                    modifier = Modifier.padding(vertical = spacing.xs),
                                )
                            }
                            is BodyPieces.Piece.Image -> EditorImage(index, pieces, placements, state.images, state.selectedImage, imageActions)
                        }
                    }
                }
                Spacer(Modifier.height(spacing.xxl))
            }
            if (voice.showMicDenied) MicDeniedLine(voiceActions.openAppSettings, voiceActions.dismissMicDenied)
            // Formatting appears only while writing the body (DESIGN.md: controls only when needed).
            if (bodyFocused) {
                FormatBar(onFormat, showMic = voice.voiceEnabled, onMic = voiceActions.micTap, onImage = { showAddImage = true })
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding(),
        )
    }

    if (state.showCoverSheet) {
        ModalBottomSheet(
            onDismissRequest = onDismissCoverSheet,
            // Opens fully: with a cover set there are more options than half a screen holds.
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.background,
            contentColor = colors.onBackground,
            shape = CommunisTheme.shapes.extraLarge,
        ) {
            CoverSheet(
                keepLabel = when {
                    state.cover != null -> stringResource(R.string.cover_keep_image)
                    state.canKeepCover -> stringResource(R.string.cover_keep)
                    else -> null
                },
                isDrawing = state.coverIsDrawing,
                onDraw = onDrawOnCover,
                onRemoveDrawing = { confirmRemoveCoverDrawing = true },
                canPaste = canPaste,
                canFindOnWeb = canFindOnWeb,
                onPickFromDevice = onPickFromDevice,
                onTakePhoto = onTakeCoverPhoto.takeIf { canCamera },
                onPaste = onPaste,
                onFindOnWeb = onFindOnWeb,
                onChoose = onCoverChosen,
            )
        }
    }

    state.details.linkSheet?.let { LinkSheet(it, detailsActions) }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = state.experiencedOn.toEpochDay() * MILLIS_PER_DAY)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { onDateChange(LocalDate.ofEpochDay(it / MILLIS_PER_DAY)) }
                    showDatePicker = false
                }) { Text(stringResource(R.string.editor_date_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.editor_date_cancel)) }
            },
        ) { DatePicker(state = pickerState) }
    }

    if (confirmRemoveCoverDrawing) {
        ConfirmDialog(
            title = stringResource(R.string.drawing_remove_title),
            body = stringResource(R.string.drawing_remove_body),
            confirm = stringResource(R.string.drawing_remove_confirm),
            onConfirm = {
                confirmRemoveCoverDrawing = false
                onRemoveCoverDrawing()
            },
            onDismiss = { confirmRemoveCoverDrawing = false },
        )
    }

    state.letterDate?.takeIf { showOpensOnPicker }?.let { date ->
        // Only later days: a letter opens in the future.
        val later = remember(state.today) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis / MILLIS_PER_DAY > state.today.toEpochDay()
                override fun isSelectableYear(year: Int): Boolean = year >= state.today.year
            }
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = date.toEpochDay() * MILLIS_PER_DAY, selectableDates = later)
        DatePickerDialog(
            onDismissRequest = { showOpensOnPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { onOpensOnChange(LocalDate.ofEpochDay(it / MILLIS_PER_DAY)) }
                    showOpensOnPicker = false
                }) { Text(stringResource(R.string.editor_date_ok)) }
            },
            dismissButton = { TextButton(onClick = { showOpensOnPicker = false }) { Text(stringResource(R.string.editor_date_cancel)) } },
        ) { DatePicker(state = pickerState) }
    }

    if (showAddImage) {
        val canPasteInline = remember(showAddImage) { clipboardHasImage() }
        AddImageSheet(
            count = state.imageCount,
            canCamera = canCamera,
            canPaste = canPasteInline,
            canDraw = canDraw,
            onPhotos = {
                showAddImage = false
                onPickImages()
            },
            onCamera = {
                showAddImage = false
                onCamera()
            },
            onPaste = {
                showAddImage = false
                onPasteInline()
            },
            onDraw = {
                showAddImage = false
                onDrawBlank()
            },
            onDismiss = { showAddImage = false },
        )
    }

    if (voice.sheetOpen) {
        RecordingSheet(voice.recording, onMark = voiceActions.mark, onDone = voiceActions.done, onCancel = voiceActions.cancel)
    }

    confirmRemoveVoice?.let { id ->
        DeleteVoiceDialog(
            onConfirm = {
                confirmRemoveVoice = null
                voiceActions.removeVoice(id)
            },
            onDismiss = { confirmRemoveVoice = null },
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.editor_discard_confirm_title)) },
            text = { Text(stringResource(R.string.editor_discard_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onDiscardDraft()
                }) { Text(stringResource(R.string.editor_discard_confirm), color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.editor_keep)) }
            },
            containerColor = colors.background,
            shape = CommunisTheme.shapes.large,
        )
    }
}

@Composable
private fun DateChip(text: String, icon: ImageVector, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CommunisTheme.shapes.small,
        color = CommunisTheme.colors.background,
        contentColor = CommunisTheme.colors.onSurfaceVariant,
        border = BorderStroke(CommunisTheme.sizes.hairline, CommunisTheme.colors.outlineVariant),
        modifier = Modifier.heightIn(min = CommunisTheme.sizes.touchTarget - CommunisTheme.spacing.sm),
    ) {
        Row(Modifier.padding(horizontal = CommunisTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(CommunisTheme.sizes.icon - CommunisTheme.spacing.xxs))
            Spacer(Modifier.width(CommunisTheme.spacing.xs))
            Text(text, style = CommunisTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun FormatBar(onFormat: (FormatAction) -> Unit, showMic: Boolean = false, onMic: () -> Unit = {}, onImage: () -> Unit = {}) {
    val colors = CommunisTheme.colors
    Column {
        Box(Modifier.fillMaxWidth().height(CommunisTheme.sizes.hairline).background(colors.outlineVariant))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CommunisTheme.spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(CommunisTheme.spacing.xxs),
        ) {
            val type = CommunisTheme.typography.titleLarge
            FormatButton("B", stringResource(R.string.format_bold), type.copy(fontWeight = FontWeight.Bold)) { onFormat(FormatAction.Bold) }
            FormatButton("I", stringResource(R.string.format_italic), type.copy(fontStyle = FontStyle.Italic)) { onFormat(FormatAction.Italic) }
            FormatButton("“", stringResource(R.string.format_quote), type) { onFormat(FormatAction.Quote) }
            FormatButton("•", stringResource(R.string.format_list), type) { onFormat(FormatAction.List) }
            Spacer(Modifier.weight(1f))
            // Inline images (#136): before the mic.
            IconButton(onClick = onImage) {
                Icon(
                    CommunisIcons.Image,
                    contentDescription = stringResource(R.string.editor_add_image),
                    tint = colors.onBackground,
                    modifier = Modifier.size(CommunisTheme.sizes.icon),
                )
            }
            // Voice notes (#122): last in the row; hidden when Settings → Voice notes is off.
            if (showMic) {
                IconButton(onClick = onMic) {
                    Icon(
                        CommunisIcons.Mic,
                        contentDescription = stringResource(R.string.voice_record),
                        tint = colors.onBackground,
                        modifier = Modifier.size(CommunisTheme.sizes.icon),
                    )
                }
            }
        }
    }
}

@Composable
private fun FormatButton(glyph: String, label: String, style: androidx.compose.ui.text.TextStyle, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .size(CommunisTheme.sizes.touchTarget)
            .semantics(mergeDescendants = false) { contentDescription = label },
    ) {
        Text(glyph, style = style, color = CommunisTheme.colors.onBackground, modifier = Modifier.semantics { contentDescription = label })
    }
}

/**
 * Save → cover choice (DESIGN.md, DECISIONS.md #112): Keep · From your photos · Paste image (only
 * when the clipboard holds an image) · Find on the web (the user's own browser) · Designed cover.
 */
@Composable
private fun CoverSheet(
    keepLabel: String?,
    isDrawing: Boolean,
    onDraw: () -> Unit,
    onRemoveDrawing: () -> Unit,
    canPaste: Boolean,
    canFindOnWeb: Boolean,
    onPickFromDevice: () -> Unit,
    /** Null when no camera app exists. */
    onTakePhoto: (() -> Unit)?,
    onPaste: () -> Unit,
    onFindOnWeb: () -> Unit,
    onChoose: (CoverChoice) -> Unit,
) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = CommunisTheme.spacing.xl).navigationBarsPadding()) {
        Text(
            text = stringResource(R.string.cover_sheet_title),
            style = CommunisTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = CommunisTheme.spacing.lg, vertical = CommunisTheme.spacing.sm),
        )
        keepLabel?.let {
            SheetOption(it, null) { onChoose(CoverChoice.Keep) }
            // Drawing on the cover (#143): the photo stays underneath.
            if (isDrawing) {
                SheetOption(stringResource(R.string.image_edit_drawing), null, onDraw)
                SheetOption(stringResource(R.string.image_remove_drawing), null, onRemoveDrawing)
            } else {
                SheetOption(stringResource(R.string.cover_draw_on), stringResource(R.string.cover_draw_on_hint), onDraw)
            }
        }
        SheetOption(stringResource(R.string.cover_from_device), null, onPickFromDevice)
        onTakePhoto?.let { SheetOption(stringResource(R.string.cover_take_photo), null, it) }
        if (canPaste) SheetOption(stringResource(R.string.cover_paste), null, onPaste)
        if (canFindOnWeb) SheetOption(stringResource(R.string.cover_find_web), stringResource(R.string.cover_find_web_hint), onFindOnWeb)
        SheetOption(stringResource(R.string.cover_skip), stringResource(R.string.cover_skip_hint)) { onChoose(CoverChoice.Default) }
    }
}

/** A cover that arrived before saving, as a small thumbnail beside the date (All-entries style). */
@Composable
private fun PendingCover(file: java.io.File?, adding: Boolean) {
    val sizes = CommunisTheme.sizes
    when {
        adding -> Text(
            stringResource(R.string.editor_cover_adding),
            style = CommunisTheme.type.meta,
            color = CommunisTheme.palette.faint,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        file != null -> {
            val label = stringResource(R.string.editor_cover_label)
            EntryCover(
                cover = CoverUi.Image(file, null, CoverPalettes.forEntry(null, file.name), null),
                titleSize = CoverTitle.None,
                modifier = Modifier
                    .size(sizes.thumbWidth, sizes.thumbHeight)
                    .coverFrame(CommunisTheme.shapeTokens.coverSmall)
                    .semantics { contentDescription = label },
            )
        }
    }
}

@Composable
private fun SheetOption(title: String, hint: String?, onClick: () -> Unit) {
    Surface(onClick = onClick, color = CommunisTheme.colors.background, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .heightIn(min = CommunisTheme.sizes.touchTarget + CommunisTheme.spacing.sm)
                .padding(horizontal = CommunisTheme.spacing.lg, vertical = CommunisTheme.spacing.sm),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(title, style = CommunisTheme.typography.titleMedium)
            hint?.let { Text(it, style = CommunisTheme.typography.bodySmall, color = CommunisTheme.colors.onSurfaceVariant) }
        }
    }
}

/** One calm line after the mic permission was refused (#122), with a way to the app's settings. */
@Composable
private fun MicDeniedLine(onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    val palette = CommunisTheme.palette
    Column {
        Box(Modifier.fillMaxWidth().height(CommunisTheme.sizes.hairline).background(palette.hairline))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = CommunisTheme.spacing.lg, end = CommunisTheme.spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.voice_mic_denied),
                style = CommunisTheme.type.metaLarge,
                color = palette.muted,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            TextButton(onClick = onOpenSettings) {
                Text(stringResource(R.string.voice_open_settings), style = CommunisTheme.typography.labelLarge, color = palette.accentText)
            }
            IconButton(onClick = onDismiss) {
                Icon(CommunisIcons.Close, contentDescription = stringResource(R.string.editor_close), tint = palette.faint, modifier = Modifier.size(CommunisTheme.sizes.icon))
            }
        }
    }
}

/** Shared audio being re-encoded (#124): progress and a Stop. */
@Composable
private fun AudioImportRow(progress: Float, onCancel: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = CommunisTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.voice_importing, (progress * 100).toInt()),
            style = CommunisTheme.type.metaLarge,
            color = CommunisTheme.palette.faint,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        TextButton(onClick = onCancel) {
            Text(stringResource(R.string.voice_import_cancel), style = CommunisTheme.typography.labelLarge, color = CommunisTheme.palette.muted)
        }
    }
}

private fun VoiceError.messageRes(): Int = when (this) {
    VoiceError.MicBusy -> R.string.voice_error_mic_busy
    VoiceError.RecordingFailed -> R.string.voice_error_failed
    VoiceError.NothingRecorded -> R.string.voice_error_empty
}

/** Null: [EditorError.ImageLimitReached] is a plural with the limit, formatted where it is shown. */
private fun EditorError.messageRes(): Int? = when (this) {
    EditorError.AudioNotAudio -> R.string.error_audio_not_audio
    EditorError.AudioTooLarge -> R.string.error_audio_too_large
    EditorError.AudioTooLong -> R.string.error_audio_too_long
    EditorError.AudioTooShort -> R.string.error_audio_too_short
    EditorError.AudioUnreadable -> R.string.error_audio_unreadable
    EditorError.ClipboardEmpty -> R.string.cover_paste_none
    EditorError.WebSearchUnavailable -> R.string.cover_find_web_none
    EditorError.ImageUnsupported -> R.string.error_image_unsupported
    EditorError.ImageTooLarge -> R.string.error_image_too_large
    EditorError.ImageFailed -> R.string.error_image_failed
    EditorError.ImageLimitReached -> null
    EditorError.CameraFailed -> R.string.error_camera_failed
    EditorError.CameraUnavailable -> R.string.error_camera_none
    EditorError.DrawingFailed -> R.string.drawing_failed
    EditorError.SaveFailed -> R.string.error_save_failed
    EditorError.EntryMissing -> R.string.entry_missing
}

private const val MILLIS_PER_DAY = 86_400_000L

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun EditorScreenPreview() {
    CommunisTheme {
        EditorScreen(
            state = EditorUiState(
                isLoading = false,
                title = "Perfect Days",
                body = TextFieldValue("Toilets, trees and **Lou Reed**."),
                experiencedOn = LocalDate.of(2026, 12, 8),
                hasDraft = true,
            ),
            onClose = {}, onTitleChange = {}, onBodyChange = {}, onDateChange = {}, onFormat = {}, onSave = {},
            onDismissCoverSheet = {}, onPickFromDevice = {}, onCoverChosen = {}, onDiscardDraft = {}, onErrorShown = {},
        )
    }
}

@Preview(showBackground = true, heightDp = 1200)
@Composable
private fun EditorDetailsPreview() {
    CommunisTheme(darkTheme = false) {
        EditorScreen(
            state = EditorUiState(
                isLoading = false,
                title = "Frieren, episode 10",
                body = TextFieldValue("The flashback with the bell. I didn't expect to cry the second time."),
                experiencedOn = LocalDate.of(2026, 12, 8),
                details = previewFrieren(),
            ),
            onClose = {}, onTitleChange = {}, onBodyChange = {}, onDateChange = {}, onFormat = {}, onSave = {},
            onDismissCoverSheet = {}, onPickFromDevice = {}, onCoverChosen = {}, onDiscardDraft = {}, onErrorShown = {},
        )
    }
}

@Preview(showBackground = true, heightDp = 1200, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EditorDetailsDarkPreview() {
    CommunisTheme(darkTheme = true) {
        EditorScreen(
            state = EditorUiState(
                isLoading = false,
                title = "Perfect Days",
                body = TextFieldValue("Toilets, trees and **Lou Reed**."),
                experiencedOn = LocalDate.of(2026, 12, 8),
                details = io.github.akileshd.communis.feature.editor.details.DetailsUi(expanded = true, inComfortPile = true),
            ),
            onClose = {}, onTitleChange = {}, onBodyChange = {}, onDateChange = {}, onFormat = {}, onSave = {},
            onDismissCoverSheet = {}, onPickFromDevice = {}, onCoverChosen = {}, onDiscardDraft = {}, onErrorShown = {},
        )
    }
}
