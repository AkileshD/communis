package io.github.akileshd.communis.feature.editor.images

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.ImageGroup
import io.github.akileshd.communis.core.designsystem.component.InlineImageBlock
import io.github.akileshd.communis.core.designsystem.component.InlineImageUi
import io.github.akileshd.communis.domain.model.ImageLayout
import io.github.akileshd.communis.domain.model.ImageLimit
import io.github.akileshd.communis.domain.model.ImageToken
import io.github.akileshd.communis.domain.text.BodyPieces
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.domain.text.LayoutResolver

/** What the editor's inline images can do (DESIGN.md → Editor, DECISIONS.md #136–#143). */
@Immutable
data class EditorImageActions(
    val select: (Int?) -> Unit = {},
    val setLayout: (Int, ImageLayout) -> Unit = { _, _ -> },
    val setCaption: (Int, String?) -> Unit = { _, _ -> },
    /** Draw on a photo, or edit a drawing. */
    val draw: (Int) -> Unit = {},
    val removeDrawing: (Int) -> Unit = {},
    val move: (Int, Boolean) -> Unit = { _, _ -> },
    val remove: (Int) -> Unit = {},
)

/** The editor's body pieces as layout slots, so the preview matches the entry view (#137). */
fun editorPlacements(pieces: List<BodyPieces.Piece>, images: Map<String, InlineImageUi>, fontScale: Float): Map<Int, LayoutResolver.Placement> =
    LayoutResolver.resolve(
        pieces.map { p ->
            when (p) {
                is BodyPieces.Piece.Text -> if (p.text.isBlank()) LayoutResolver.Slot.Blank else LayoutResolver.Slot.Text
                is BodyPieces.Piece.Voice -> LayoutResolver.Slot.Other
                is BodyPieces.Piece.Image -> images[p.token.id]?.let { LayoutResolver.Slot.Image(p.token.id, p.token.layout, it.aspect) }
                    ?: LayoutResolver.Slot.Blank
            }
        },
        fontScale,
    )

/** Piece indices drawn by an earlier group's first image (the rest of the group and the blank text between). */
fun groupedTail(placements: Map<Int, LayoutResolver.Placement>): Set<Int> =
    placements.values.filter { it.groupSize > 1 }.map { it.groupStart }.distinct().flatMap { start ->
        val last = placements.filterValues { it.groupStart == start }.keys.max()
        (start + 1)..last
    }.toSet()

/**
 * One inline image (or the group that starts at [index]) in the editor, drawn as it will read, with
 * the chip row under it when it (or one of its group) is selected.
 */
@Composable
fun EditorImage(
    index: Int,
    pieces: List<BodyPieces.Piece>,
    placements: Map<Int, LayoutResolver.Placement>,
    images: Map<String, InlineImageUi>,
    selected: Int?,
    actions: EditorImageActions,
) {
    val piece = pieces.getOrNull(index) as? BodyPieces.Piece.Image ?: return
    val place = placements[index] ?: return
    val bleed = CommunisTheme.spacing.lg
    val members = if (place.groupSize > 1) {
        placements.filterValues { it.groupStart == place.groupStart }.keys.sorted()
    } else {
        listOf(index)
    }
    Column {
        if (members.size > 1) {
            val uis = members.mapNotNull { i -> tokenAt(pieces, i)?.let { t -> images[t.id]?.copy(caption = t.caption) } }
            ImageGroup(
                images = uis,
                onClick = { id -> actions.select(members.firstOrNull { tokenAt(pieces, it)?.id == id }) },
                selectedId = selected?.takeIf { it in members }?.let { tokenAt(pieces, it)?.id },
            )
        } else {
            val ui = images[piece.token.id]?.copy(caption = piece.token.caption) ?: return@Column
            InlineImageBlock(ui, place.layout, bleed, onClick = { actions.select(index) }, selected = selected == index)
        }
        val sel = selected?.takeIf { it in members }
        if (sel != null) {
            val token = tokenAt(pieces, sel)
            if (token != null) {
                ImageToolbar(
                    token = token,
                    resolved = placements[sel]?.layout ?: ImageLayout.Inset,
                    drawing = images[token.id]?.drawing == true,
                    hasBase = images[token.id]?.hasBase == true,
                    index = sel,
                    actions = actions,
                )
            }
        }
    }
}

private fun tokenAt(pieces: List<BodyPieces.Piece>, i: Int): ImageToken? = (pieces.getOrNull(i) as? BodyPieces.Piece.Image)?.token

/** Layout chips (Search chip style), then Caption · Draw on it · Move up · Move down · Remove. */
@Composable
private fun ImageToolbar(token: ImageToken, resolved: ImageLayout, drawing: Boolean, hasBase: Boolean, index: Int, actions: EditorImageActions) {
    val spacing = CommunisTheme.spacing
    var captioning by rememberSaveable { mutableStateOf(false) }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    var confirmRemoveDrawing by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom = spacing.sm)) {
        Text(
            stringResource(R.string.layout_label).uppercase(),
            style = CommunisTheme.type.sectionLabel,
            color = CommunisTheme.palette.faint,
            modifier = Modifier.padding(top = spacing.xs, bottom = spacing.xs),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            val auto = if (token.layout == ImageLayout.Auto) {
                stringResource(R.string.layout_auto_chosen, layoutName(resolved))
            } else {
                stringResource(R.string.layout_auto)
            }
            LayoutChip(auto, null, token.layout == ImageLayout.Auto) { actions.setLayout(index, ImageLayout.Auto) }
            listOf(ImageLayout.Full, ImageLayout.Pair, ImageLayout.WrapLeft, ImageLayout.WrapRight, ImageLayout.Inset, ImageLayout.Scrap).forEach { l ->
                LayoutChip(layoutName(l), layoutA11y(l), token.layout == l) { actions.setLayout(index, l) }
            }
        }
        FlowRow(Modifier.padding(top = spacing.xs), horizontalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            ActionText(stringResource(R.string.image_caption)) { captioning = true }
            ActionText(stringResource(if (drawing) R.string.image_edit_drawing else R.string.image_draw_on)) { actions.draw(index) }
            if (hasBase) ActionText(stringResource(R.string.image_remove_drawing)) { confirmRemoveDrawing = true }
            ActionText(stringResource(R.string.image_move_up)) { actions.move(index, true) }
            ActionText(stringResource(R.string.image_move_down)) { actions.move(index, false) }
            ActionText(stringResource(R.string.image_remove), destructive = true) { confirmRemove = true }
        }
    }
    if (captioning) {
        CaptionDialog(token.caption, onDone = {
            captioning = false
            actions.setCaption(index, it)
        }, onDismiss = { captioning = false })
    }
    if (confirmRemove) {
        ConfirmDialog(
            title = stringResource(R.string.image_remove_title),
            body = stringResource(R.string.image_remove_body),
            confirm = stringResource(R.string.image_remove_confirm),
            onConfirm = {
                confirmRemove = false
                actions.remove(index)
            },
            onDismiss = { confirmRemove = false },
        )
    }
    if (confirmRemoveDrawing) {
        ConfirmDialog(
            title = stringResource(R.string.drawing_remove_title),
            body = stringResource(R.string.drawing_remove_body),
            confirm = stringResource(R.string.drawing_remove_confirm),
            onConfirm = {
                confirmRemoveDrawing = false
                actions.removeDrawing(index)
            },
            onDismiss = { confirmRemoveDrawing = false },
        )
    }
}

@Composable
private fun layoutName(l: ImageLayout): String = stringResource(
    when (l) {
        ImageLayout.Auto -> R.string.layout_auto
        ImageLayout.Full -> R.string.layout_full
        ImageLayout.Pair -> R.string.layout_pair
        ImageLayout.WrapLeft -> R.string.layout_wrap_left
        ImageLayout.WrapRight -> R.string.layout_wrap_right
        ImageLayout.Inset -> R.string.layout_inset
        ImageLayout.Scrap -> R.string.layout_scrap
    },
)

@Composable
private fun layoutA11y(l: ImageLayout): String? = when (l) {
    ImageLayout.WrapLeft -> stringResource(R.string.layout_wrap_left_a11y)
    ImageLayout.WrapRight -> stringResource(R.string.layout_wrap_right_a11y)
    else -> null
}

/** The Search filter-chip treatment: hairline stroke; active = Marigold stroke and text. */
@Composable
private fun LayoutChip(label: String, a11y: String?, active: Boolean, onClick: () -> Unit) {
    val palette = CommunisTheme.palette
    val sizes = CommunisTheme.sizes
    Surface(
        onClick = onClick,
        shape = CommunisTheme.shapeTokens.chip,
        color = if (active) palette.background else palette.raised,
        contentColor = if (active) palette.accentText else palette.muted,
        border = BorderStroke(sizes.hairline, if (active) palette.accentText else palette.chipStroke),
        modifier = Modifier
            .heightIn(min = sizes.touchTarget - CommunisTheme.spacing.xs)
            .semantics {
                role = Role.RadioButton
                selected = active
                a11y?.let { contentDescription = it }
            },
    ) {
        Box(Modifier.padding(horizontal = CommunisTheme.spacing.sm), contentAlignment = Alignment.Center) {
            Text(label, style = CommunisTheme.type.chipTitle)
        }
    }
}

@Composable
private fun ActionText(label: String, destructive: Boolean = false, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = CommunisTheme.sizes.touchTarget)) {
        Text(label, style = CommunisTheme.type.action, color = if (destructive) CommunisTheme.colors.error else CommunisTheme.palette.muted)
    }
}

/** Asks before something is taken away. */
@Composable
internal fun ConfirmDialog(title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = CommunisTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = colors.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.editor_keep)) } },
        containerColor = colors.background,
        shape = CommunisTheme.shapes.large,
    )
}

/** Caption (#136): one line, ≤ 140 characters, with a counter. Empty removes it. */
@Composable
private fun CaptionDialog(initial: String?, onDone: (String?) -> Unit, onDismiss: () -> Unit) {
    val palette = CommunisTheme.palette
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(initial.orEmpty(), TextRange(initial.orEmpty().length))) }
    val text = field.text
    // Ready to type at once, at the end of what is there.
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val max = BodyTokens.MAX_CAPTION
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.image_caption)) },
        text = {
            Column {
                BasicTextField(
                    value = field,
                    onValueChange = { v -> if (v.text.codePointCount(0, v.text.length) <= max) field = v },
                    singleLine = true,
                    textStyle = CommunisTheme.type.body.copy(color = palette.reading),
                    cursorBrush = SolidColor(palette.accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    decorationBox = { inner ->
                        Column {
                            Box {
                                if (text.isEmpty()) Text(stringResource(R.string.image_caption_hint), style = CommunisTheme.type.body, color = palette.faint)
                                inner()
                            }
                            Spacer(Modifier.height(CommunisTheme.spacing.xxs))
                            Box(Modifier.fillMaxWidth().height(CommunisTheme.sizes.hairline).background(palette.chipStroke))
                        }
                    },
                )
                Text(
                    stringResource(R.string.image_caption_count, text.codePointCount(0, text.length), max),
                    style = CommunisTheme.type.meta,
                    color = palette.faint,
                    modifier = Modifier.align(Alignment.End).padding(top = CommunisTheme.spacing.xxs),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onDone(text) }) { Text(stringResource(R.string.image_caption_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.editor_date_cancel)) } },
        containerColor = CommunisTheme.colors.background,
        shape = CommunisTheme.shapes.large,
    )
}

/**
 * Add an image (DESIGN.md → Editor, #138): From your photos · Camera (only when a camera app
 * exists) · Paste image (only when the clipboard holds one) · Draw on a blank page, with a quiet
 * "3 of 12" count. At the limit every option is disabled and one line says why.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddImageSheet(
    count: Int,
    canCamera: Boolean,
    canPaste: Boolean,
    canDraw: Boolean,
    onPhotos: () -> Unit,
    onCamera: () -> Unit,
    onPaste: () -> Unit,
    onDraw: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = CommunisTheme.colors
    val full = ImageLimit.remaining(count) == 0
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background,
        contentColor = colors.onBackground,
        shape = CommunisTheme.shapes.extraLarge,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = CommunisTheme.spacing.xl).navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = CommunisTheme.spacing.lg, vertical = CommunisTheme.spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.add_image_title), style = CommunisTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                Text(
                    stringResource(R.string.add_image_count, count, ImageLimit.PER_ENTRY),
                    style = CommunisTheme.type.metaLarge,
                    color = CommunisTheme.palette.faint,
                )
            }
            if (full) {
                Text(
                    pluralStringResource(R.plurals.add_image_full, ImageLimit.PER_ENTRY, ImageLimit.PER_ENTRY),
                    style = CommunisTheme.type.metaLarge,
                    color = CommunisTheme.palette.muted,
                    modifier = Modifier
                        .padding(horizontal = CommunisTheme.spacing.lg, vertical = CommunisTheme.spacing.xs)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            SheetOption(stringResource(R.string.add_image_photos), !full, onPhotos)
            if (canCamera) SheetOption(stringResource(R.string.add_image_camera), !full, onCamera)
            if (canPaste) SheetOption(stringResource(R.string.add_image_paste), !full, onPaste)
            if (canDraw) SheetOption(stringResource(R.string.add_image_draw), !full, onDraw)
        }
    }
}

@Composable
private fun SheetOption(title: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, color = CommunisTheme.colors.background, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .heightIn(min = CommunisTheme.sizes.touchTarget + CommunisTheme.spacing.sm)
                .padding(horizontal = CommunisTheme.spacing.lg, vertical = CommunisTheme.spacing.sm),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(title, style = CommunisTheme.typography.titleMedium, color = if (enabled) CommunisTheme.colors.onBackground else CommunisTheme.palette.faint)
        }
    }
}

/** Inline images being imported: one quiet line (polite live region). */
@Composable
fun AddingImagesLine() {
    Text(
        stringResource(R.string.image_adding),
        style = CommunisTheme.type.meta,
        color = CommunisTheme.palette.faint,
        modifier = Modifier.padding(vertical = CommunisTheme.spacing.xs).semantics { liveRegion = LiveRegionMode.Polite },
    )
}
