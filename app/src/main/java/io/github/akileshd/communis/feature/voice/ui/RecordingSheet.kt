package io.github.akileshd.communis.feature.voice.ui

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.storage.audio.AudioLimits
import io.github.akileshd.communis.feature.voice.domain.RecordingPhase
import io.github.akileshd.communis.feature.voice.domain.RecordingState
import io.github.akileshd.communis.feature.voice.domain.VoiceTime

/**
 * The recording sheet (DESIGN.md → Recording sheet): big serif timer, the live waveform in the
 * accent with ticks where marks were dropped, Mark · Done · Cancel. It can't be swiped away;
 * Cancel (and back) ask before discarding. The screen stays on while it shows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordingSheet(state: RecordingState, onMark: () -> Unit, onDone: () -> Unit, onCancel: () -> Unit) {
    var confirmCancel by rememberSaveable { mutableStateOf(false) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != SheetValue.Hidden })
    KeepScreenOn()
    ModalBottomSheet(
        onDismissRequest = { confirmCancel = true },
        sheetState = sheet,
        containerColor = CommunisTheme.palette.raised,
        contentColor = CommunisTheme.palette.ink,
        shape = CommunisTheme.shapes.extraLarge,
    ) {
        RecordingContent(state, onMark, onDone, onCancel = { confirmCancel = true })
    }
    if (confirmCancel) {
        val palette = CommunisTheme.palette
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            containerColor = palette.raised,
            shape = CommunisTheme.shapes.large,
            title = { Text(stringResource(R.string.voice_discard_title)) },
            text = { Text(stringResource(R.string.voice_discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancel = false
                    onCancel()
                }) { Text(stringResource(R.string.voice_discard_confirm), color = palette.error) }
            },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text(stringResource(R.string.voice_keep_recording)) } },
        )
    }
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/** Sheet body, stateless (also used by the preview). */
@Composable
internal fun RecordingContent(state: RecordingState, onMark: () -> Unit, onDone: () -> Unit, onCancel: () -> Unit) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    val sizes = CommunisTheme.sizes
    val recording = state.phase == RecordingPhase.Recording
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = spacing.lg, end = spacing.lg, bottom = spacing.lg),
    ) {
        Text(
            stringResource(R.string.voice_recording).uppercase(),
            style = CommunisTheme.type.sectionLabel,
            color = palette.muted,
        )
        Spacer(Modifier.height(spacing.xs))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(VoiceTime.format(state.elapsedMs), style = CommunisTheme.type.recordTimer, color = palette.ink)
            Spacer(Modifier.width(spacing.xs))
            Text(
                stringResource(R.string.voice_of_cap, VoiceTime.format(AudioLimits.MAX_RECORDING_MS)),
                style = CommunisTheme.type.metaLarge,
                color = palette.faint,
                modifier = Modifier.padding(bottom = spacing.xs),
            )
        }
        Text(
            if (state.nearEnd) stringResource(R.string.voice_near_end) else "",
            style = CommunisTheme.type.metaLarge,
            color = palette.accentText,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Spacer(Modifier.height(spacing.md))
        LiveWaveform(state)
        Spacer(Modifier.height(spacing.lg))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = sizes.touchTarget)) {
                Text(stringResource(R.string.voice_cancel), style = CommunisTheme.typography.labelLarge, color = palette.muted)
            }
            Spacer(Modifier.weight(1f))
            val markLabel = stringResource(R.string.voice_mark_label)
            Surface(
                onClick = onMark,
                enabled = recording,
                shape = CommunisTheme.shapes.small,
                color = palette.raised,
                contentColor = palette.ink,
                border = BorderStroke(sizes.hairline, palette.chipStroke),
                modifier = Modifier.heightIn(min = sizes.touchTarget).semantics { contentDescription = markLabel },
            ) {
                Row(Modifier.padding(horizontal = spacing.md, vertical = spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    Icon(CommunisIcons.Marker, contentDescription = null, modifier = Modifier.size(sizes.icon - spacing.xxs))
                    Spacer(Modifier.width(spacing.xs))
                    Text(stringResource(R.string.voice_mark), style = CommunisTheme.typography.labelLarge)
                }
            }
            Surface(
                onClick = onDone,
                enabled = recording,
                shape = CommunisTheme.shapes.small,
                color = palette.accent,
                contentColor = palette.onAccent,
                modifier = Modifier.heightIn(min = sizes.touchTarget),
            ) {
                Row(Modifier.padding(horizontal = spacing.lg, vertical = spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.voice_done), style = CommunisTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** The last few seconds scroll in from the right, in the accent; Ink ticks at marks. */
@Composable
private fun LiveWaveform(state: RecordingState) {
    val sizes = CommunisTheme.sizes
    val accent = CommunisTheme.palette.accentText
    val tick = CommunisTheme.palette.ink
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(sizes.liveWaveformHeight),
    ) {
        val bar = sizes.waveformBar.toPx()
        val gap = sizes.waveformGap.toPx()
        val slots = ((size.width + gap) / (bar + gap)).toInt().coerceAtLeast(1)
        val peaks = state.peaks.takeLast(slots)
        val loudest = MAX_AMPLITUDE
        val cy = size.height / 2
        val start = slots - peaks.size
        peaks.forEachIndexed { i, p ->
            val h = (p.toFloat() / loudest * size.height).coerceIn(bar, size.height)
            val x = (start + i) * (bar + gap)
            drawRoundRect(accent, topLeft = Offset(x, cy - h / 2), size = Size(bar, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(bar / 2))
        }
        // Ticks: each mark sits at the tick index it was dropped on.
        val tickMs = state.elapsedMs.toFloat() / state.peaks.size.coerceAtLeast(1)
        state.marks.forEach { m ->
            val index = (m / tickMs.coerceAtLeast(1f)).toInt()
            val fromEnd = state.peaks.size - index
            if (fromEnd in 0..slots) {
                val x = (slots - fromEnd) * (bar + gap)
                drawRect(tick, topLeft = Offset(x, 0f), size = Size(2f, sizes.markerTick.toPx()))
            }
        }
    }
}

private const val MAX_AMPLITUDE = 22_000f

@Preview(showBackground = true, widthDp = 375)
@Composable
private fun RecordingSheetLightPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.raised) { RecordingContent(previewRecording(), {}, {}, {}) }
    }
}

@Preview(showBackground = true, widthDp = 375, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RecordingSheetDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.raised) { RecordingContent(previewRecording().copy(elapsedMs = 272_000, nearEnd = true), {}, {}, {}) }
    }
}

private fun previewRecording() = RecordingState(
    phase = RecordingPhase.Recording,
    elapsedMs = 21_400,
    peaks = List(428) { i -> (((kotlin.math.sin(i / 6.0) + 1.1) * 6000) + (i * 997 % 5000)).toInt() },
    marks = listOf(8_000, 17_500),
)
