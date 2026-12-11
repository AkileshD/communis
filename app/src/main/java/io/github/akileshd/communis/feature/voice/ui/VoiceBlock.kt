package io.github.akileshd.communis.feature.voice.ui

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.CommunisMenu
import io.github.akileshd.communis.core.designsystem.component.CommunisMenuItem
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.domain.model.AudioRef
import io.github.akileshd.communis.domain.model.AudioSource
import io.github.akileshd.communis.domain.model.VoiceMarker
import io.github.akileshd.communis.domain.model.VoiceNote
import io.github.akileshd.communis.feature.voice.domain.VoiceTime
import java.time.Instant

/**
 * A voice note in a body (DESIGN.md → Voice block), the same in the editor and the entry view:
 * play/pause, the waveform with marker ticks (tap or drag to seek), elapsed / total, and the
 * markers as quiet rows (tap seeks; long-press renames or deletes). [onMark] shows a Mark button
 * while playing; [onLongPress] (editor) lets the block be deleted.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VoiceBlock(
    note: VoiceNote,
    isPlaying: Boolean,
    positionMs: Long,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onRenameMarker: (VoiceMarker, String) -> Unit,
    onDeleteMarker: (VoiceMarker) -> Unit,
    modifier: Modifier = Modifier,
    onMark: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    /** The player could not open this note's file: one calm line instead of a crash. */
    unavailable: Boolean = false,
) {
    val palette = CommunisTheme.palette
    val spacing = CommunisTheme.spacing
    val sizes = CommunisTheme.sizes
    val duration = note.audio.durationMs.coerceAtLeast(1)
    val a11y = voiceDescription(note)
    val deleteLabel = stringResource(R.string.voice_delete_action)
    Surface(
        shape = CommunisTheme.shapes.large,
        color = palette.raised,
        contentColor = palette.ink,
        border = BorderStroke(sizes.hairline, palette.chipStroke),
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onLongPress != null) {
                    Modifier
                        .combinedClickable(onClick = {}, onLongClick = onLongPress, onLongClickLabel = deleteLabel)
                        .semantics { customActions = listOf(CustomAccessibilityAction(deleteLabel) { onLongPress(); true }) }
                } else {
                    Modifier
                },
            ),
    ) {
        Column(Modifier.padding(spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlayButton(isPlaying, a11y, onTogglePlay)
                Spacer(Modifier.width(spacing.xs))
                Waveform(
                    peaks = note.audio.waveform,
                    progress = (positionMs.toFloat() / duration).coerceIn(0f, 1f),
                    markers = note.markers.map { it.positionMs.toFloat() / duration },
                    durationMs = duration,
                    positionMs = positionMs,
                    onSeek = onSeek,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = sizes.touchTarget + spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.voice_elapsed, VoiceTime.format(positionMs), VoiceTime.format(note.audio.durationMs)),
                    style = CommunisTheme.type.voiceTime,
                    color = palette.faint,
                    modifier = Modifier.weight(1f),
                )
                if (onMark != null && isPlaying) {
                    TextButton(onClick = onMark, modifier = Modifier.heightIn(min = sizes.touchTarget)) {
                        Icon(CommunisIcons.Marker, contentDescription = null, tint = palette.muted, modifier = Modifier.size(sizes.icon - spacing.xxs))
                        Spacer(Modifier.width(spacing.xxs))
                        Text(
                            stringResource(R.string.voice_mark),
                            style = CommunisTheme.type.meta,
                            color = palette.muted,
                            modifier = Modifier.semantics { contentDescription = "" },
                        )
                    }
                }
            }
            if (unavailable) {
                Text(
                    stringResource(R.string.voice_unavailable),
                    style = CommunisTheme.type.meta,
                    color = palette.error,
                    modifier = Modifier
                        .padding(start = sizes.touchTarget + spacing.xs)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            note.markers.forEach { marker ->
                MarkerRow(marker, onSeek = { onSeek(marker.positionMs) }, onRename = { onRenameMarker(marker, it) }, onDelete = { onDeleteMarker(marker) })
            }
        }
    }
}

/** "Voice note, 2 minutes 14 seconds, 3 markers" (TalkBack). */
@Composable
fun voiceDescription(note: VoiceNote): String {
    val (m, s) = VoiceTime.minutesSeconds(note.audio.durationMs)
    val parts = buildList {
        if (m > 0) add(pluralStringResource(R.plurals.voice_minutes, m, m))
        add(pluralStringResource(R.plurals.voice_seconds, s, s))
    }.joinToString(" ")
    val markers = pluralStringResource(R.plurals.voice_markers, note.markers.size, note.markers.size)
    return stringResource(R.string.voice_a11y, "$parts, $markers")
}

@Composable
private fun PlayButton(playing: Boolean, description: String, onClick: () -> Unit) {
    val sizes = CommunisTheme.sizes
    val palette = CommunisTheme.palette
    val label = stringResource(if (playing) R.string.voice_pause else R.string.voice_play)
    Box(
        Modifier
            .size(sizes.touchTarget)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                stateDescription = label
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = palette.ink,
            contentColor = palette.background,
            modifier = Modifier.size(sizes.voicePlay).semantics { contentDescription = label },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(if (playing) CommunisIcons.Pause else CommunisIcons.Play, contentDescription = null, modifier = Modifier.size(sizes.icon - CommunisTheme.spacing.xxs))
            }
        }
    }
}

/**
 * Bars from the stored waveform (≤ 128 buckets), the played part in the accent, marker ticks above.
 * A slider for TalkBack; tap or drag to seek.
 */
@Composable
private fun Waveform(
    peaks: List<Int>,
    progress: Float,
    markers: List<Float>,
    durationMs: Long,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sizes = CommunisTheme.sizes
    val played = CommunisTheme.palette.accentText
    val rest = CommunisTheme.palette.faint
    val tick = CommunisTheme.palette.ink
    val seekLabel = stringResource(R.string.voice_seek)
    val now = VoiceTime.format(positionMs)
    Canvas(
        modifier
            .height(sizes.touchTarget)
            .pointerInput(durationMs) {
                detectTapGestures { o -> onSeek((o.x / size.width * durationMs).toLong()) }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures { change, _ -> onSeek((change.position.x / size.width).coerceIn(0f, 1f).times(durationMs).toLong()) }
            }
            .semantics {
                contentDescription = seekLabel
                stateDescription = now
                progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                setProgress { v ->
                    onSeek((v.coerceIn(0f, 1f) * durationMs).toLong())
                    true
                }
            },
    ) {
        drawBars(peaks, progress, played, rest, sizes.waveformBar.toPx(), sizes.waveformGap.toPx(), sizes.waveformHeight.toPx())
        val tickH = sizes.markerTick.toPx()
        val top = (size.height - sizes.waveformHeight.toPx()) / 2
        markers.forEach { m ->
            val x = m.coerceIn(0f, 1f) * size.width
            drawRect(tick, topLeft = Offset(x - 1f, top - tickH), size = Size(2f, tickH))
        }
    }
}

/** Shared with the recording sheet: rounded bars across the width, played part in [played]. */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBars(
    peaks: List<Int>,
    progress: Float,
    played: Color,
    rest: Color,
    bar: Float,
    gap: Float,
    maxHeight: Float,
) {
    val slots = ((size.width + gap) / (bar + gap)).toInt().coerceAtLeast(1)
    val cy = size.height / 2
    for (i in 0 until slots) {
        val src = if (peaks.isEmpty()) 0 else peaks[(i.toLong() * peaks.size / slots).toInt().coerceIn(0, peaks.lastIndex)]
        val h = (src / 255f * maxHeight).coerceAtLeast(bar)
        val x = i * (bar + gap)
        val color = if ((i + 0.5f) / slots <= progress) played else rest
        drawRoundRect(color, topLeft = Offset(x, cy - h / 2), size = Size(bar, h), cornerRadius = CornerRadius(bar / 2))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MarkerRow(marker: VoiceMarker, onSeek: () -> Unit, onRename: (String) -> Unit, onDelete: () -> Unit) {
    val palette = CommunisTheme.palette
    var menu by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    val time = VoiceTime.format(marker.positionMs)
    val label = marker.label ?: stringResource(R.string.voice_marker_unlabelled)
    val renameLabel = stringResource(R.string.voice_marker_rename)
    val deleteLabel = stringResource(R.string.voice_marker_delete)
    val a11y = stringResource(R.string.voice_marker_a11y, time, label)
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = CommunisTheme.sizes.touchTarget)
                .combinedClickable(role = Role.Button, onClick = onSeek, onLongClick = { menu = true }, onLongClickLabel = renameLabel)
                .semantics(mergeDescendants = true) {
                    contentDescription = a11y
                    customActions = listOf(
                        CustomAccessibilityAction(renameLabel) { renaming = true; true },
                        CustomAccessibilityAction(deleteLabel) { onDelete(); true },
                    )
                }
                .padding(start = CommunisTheme.sizes.touchTarget + CommunisTheme.spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            Text(time, style = CommunisTheme.type.markerRow, color = palette.muted)
            Text(" · ", style = CommunisTheme.type.markerRow, color = palette.faint)
            Text(label, style = CommunisTheme.type.markerRow, color = if (marker.label == null) palette.faint else palette.reading)
        }
        CommunisMenu(expanded = menu, onDismiss = { menu = false }) {
            CommunisMenuItem(CommunisIcons.Pencil, renameLabel, onClick = {
                menu = false
                renaming = true
            })
            CommunisMenuItem(CommunisIcons.Trash, deleteLabel, destructive = true, onClick = {
                menu = false
                onDelete()
            })
        }
    }
    if (renaming) MarkerLabelDialog(marker.label.orEmpty(), onDismiss = { renaming = false }, onSave = {
        renaming = false
        onRename(it)
    })
}

@Composable
private fun MarkerLabelDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val palette = CommunisTheme.palette
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.raised,
        titleContentColor = palette.ink,
        shape = CommunisTheme.shapes.large,
        title = { Text(stringResource(R.string.voice_marker_rename), style = CommunisTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.codePointCount(0, it.length) <= VoiceMarker.MAX_LABEL) text = it },
                singleLine = true,
                label = { Text(stringResource(R.string.voice_marker_label_hint)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                textStyle = CommunisTheme.typography.bodyLarge,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accentText,
                    unfocusedBorderColor = palette.chipStroke,
                    focusedLabelColor = palette.accentText,
                    unfocusedLabelColor = palette.faint,
                    cursorColor = palette.accentText,
                    focusedTextColor = palette.ink,
                    unfocusedTextColor = palette.ink,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }) {
                Text(stringResource(R.string.voice_marker_save), style = CommunisTheme.typography.labelLarge, color = palette.accentText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.voice_cancel), style = CommunisTheme.typography.labelLarge, color = palette.muted)
            }
        },
    )
}

/** Confirmation before a voice note is taken out of the editor body. */
@Composable
fun DeleteVoiceDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val palette = CommunisTheme.palette
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.raised,
        shape = CommunisTheme.shapes.large,
        title = { Text(stringResource(R.string.voice_delete_title)) },
        text = { Text(stringResource(R.string.voice_delete_body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.voice_delete_confirm), color = palette.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.editor_keep)) } },
    )
}

internal fun previewNote(): VoiceNote {
    val peaks = List(96) { i -> (((kotlin.math.sin(i / 4.0) + 1.2) * 90 + (i * 37 % 50)).toInt().coerceIn(0, 255)) }
    val audio = AudioRef("a", "audio/mp4", 320_000, 134_000, peaks, AudioSource.RECORDED, Instant.EPOCH)
    return VoiceNote(
        audio,
        listOf(
            VoiceMarker("m1", "a", 42_000, "the twist", Instant.EPOCH),
            VoiceMarker("m2", "a", 88_000, null, Instant.EPOCH),
            VoiceMarker("m3", "a", 121_000, "the last shot", Instant.EPOCH),
        ),
    )
}

@Preview(showBackground = true, widthDp = 375)
@Composable
private fun VoiceBlockLightPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) {
            VoiceBlock(previewNote(), isPlaying = true, positionMs = 51_000, onTogglePlay = {}, onSeek = {}, onRenameMarker = { _, _ -> }, onDeleteMarker = {}, onMark = {}, modifier = Modifier.padding(CommunisTheme.spacing.lg))
        }
    }
}

@Preview(showBackground = true, widthDp = 375, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun VoiceBlockDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) {
            VoiceBlock(previewNote(), isPlaying = false, positionMs = 0, onTogglePlay = {}, onSeek = {}, onRenameMarker = { _, _ -> }, onDeleteMarker = {}, modifier = Modifier.padding(CommunisTheme.spacing.lg))
        }
    }
}
