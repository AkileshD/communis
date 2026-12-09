package io.github.akileshd.communis.feature.editor.ui

import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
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
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.component.rememberDateFormatter
import io.github.akileshd.communis.feature.editor.domain.CoverChoice
import java.time.LocalDate

@Composable
fun EditorRoute(
    onClose: () -> Unit,
    onSaved: (String) -> Unit,
    viewModel: EditorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.flush() }
    LaunchedEffect(state.savedEntryId, state.closed) {
        state.savedEntryId?.let { id ->
            viewModel.onNavigated()
            onSaved(id)
        }
        if (state.closed) {
            viewModel.onNavigated()
            onClose()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        // Null = the user backed out of the picker; the sheet is simply closed.
        uri?.let { viewModel.onCoverChosen(CoverChoice.Picked(it.toString())) }
    }
    EditorScreen(
        state = state,
        onClose = {
            viewModel.flush()
            onClose()
        },
        onTitleChange = viewModel::onTitleChange,
        onBodyChange = viewModel::onBodyChange,
        onDateChange = viewModel::onDateChange,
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
    )
}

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
) {
    val spacing = CommunisTheme.spacing
    val colors = CommunisTheme.colors
    var bodyFocused by remember { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val errorText = state.error?.let { stringResource(it.messageRes()) }
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbar.showSnackbar(errorText)
            onErrorShown()
        }
    }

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
                DateChip(state.experiencedOn, onClick = { showDatePicker = true })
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
                                    stringResource(R.string.editor_title_hint),
                                    style = CommunisTheme.type.entryTitle,
                                    color = colors.outline,
                                )
                            }
                            inner()
                        }
                    },
                )
                Spacer(Modifier.height(spacing.md))
                BasicTextField(
                    value = state.body,
                    onValueChange = onBodyChange,
                    textStyle = CommunisTheme.type.body.copy(color = CommunisTheme.palette.reading),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = CommunisTheme.sizes.touchTarget * 4)
                        .onFocusChanged { bodyFocused = it.isFocused },
                    decorationBox = { inner ->
                        Box {
                            if (state.body.text.isEmpty()) {
                                Text(
                                    stringResource(R.string.editor_body_hint),
                                    style = CommunisTheme.type.body,
                                    color = colors.outline,
                                )
                            }
                            inner()
                        }
                    },
                )
                Spacer(Modifier.height(spacing.xxl))
            }
            // Formatting appears only while writing the body (DESIGN.md: controls only when needed).
            if (bodyFocused) FormatBar(onFormat)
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
            containerColor = colors.background,
            contentColor = colors.onBackground,
            shape = CommunisTheme.shapes.extraLarge,
        ) {
            CoverSheet(
                canKeep = !state.isNew && state.hasCoverImage,
                onPickFromDevice = onPickFromDevice,
                onChoose = onCoverChosen,
            )
        }
    }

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
private fun DateChip(date: LocalDate, onClick: () -> Unit) {
    val text = stringResource(R.string.editor_experienced_on, rememberDateFormatter().format(date))
    Surface(
        onClick = onClick,
        shape = CommunisTheme.shapes.small,
        color = CommunisTheme.colors.background,
        contentColor = CommunisTheme.colors.onSurfaceVariant,
        border = BorderStroke(CommunisTheme.sizes.hairline, CommunisTheme.colors.outlineVariant),
        modifier = Modifier.heightIn(min = CommunisTheme.sizes.touchTarget - CommunisTheme.spacing.sm),
    ) {
        Row(Modifier.padding(horizontal = CommunisTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Icon(CommunisIcons.Calendar, contentDescription = null, modifier = Modifier.size(CommunisTheme.sizes.icon - CommunisTheme.spacing.xxs))
            Spacer(Modifier.width(CommunisTheme.spacing.xs))
            Text(text, style = CommunisTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun FormatBar(onFormat: (FormatAction) -> Unit) {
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

/** Save → cover choice (DESIGN.md). In-app images and online search arrive in later phases. */
@Composable
private fun CoverSheet(canKeep: Boolean, onPickFromDevice: () -> Unit, onChoose: (CoverChoice) -> Unit) {
    Column(Modifier.padding(bottom = CommunisTheme.spacing.xl).navigationBarsPadding()) {
        Text(
            text = stringResource(R.string.cover_sheet_title),
            style = CommunisTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = CommunisTheme.spacing.lg, vertical = CommunisTheme.spacing.sm),
        )
        if (canKeep) SheetOption(stringResource(R.string.cover_keep), null) { onChoose(CoverChoice.Keep) }
        SheetOption(stringResource(R.string.cover_from_device), null, onPickFromDevice)
        SheetOption(stringResource(R.string.cover_skip), stringResource(R.string.cover_skip_hint)) { onChoose(CoverChoice.Default) }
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

private fun EditorError.messageRes(): Int = when (this) {
    EditorError.ImageUnsupported -> R.string.error_image_unsupported
    EditorError.ImageTooLarge -> R.string.error_image_too_large
    EditorError.ImageFailed -> R.string.error_image_failed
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
