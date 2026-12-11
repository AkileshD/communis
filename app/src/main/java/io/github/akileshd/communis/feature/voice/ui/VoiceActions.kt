package io.github.akileshd.communis.feature.voice.ui

import androidx.compose.runtime.Immutable
import io.github.akileshd.communis.domain.model.VoiceMarker

/** Everything a screen can do with its voice notes; no-ops by default (previews). */
@Immutable
data class VoiceActions(
    val togglePlay: (String) -> Unit = {},
    val seek: (String, Long) -> Unit = { _, _ -> },
    val markAtPlayback: (String) -> Unit = {},
    val renameMarker: (VoiceMarker, String) -> Unit = { _, _ -> },
    val deleteMarker: (VoiceMarker) -> Unit = {},
    /** Editor only. */
    val micTap: () -> Unit = {},
    val openAppSettings: () -> Unit = {},
    val dismissMicDenied: () -> Unit = {},
    val mark: () -> Unit = {},
    val done: () -> Unit = {},
    val cancel: () -> Unit = {},
    val removeVoice: (String) -> Unit = {},
    val errorShown: () -> Unit = {},
) {
    companion object {
        fun of(vm: VoiceViewModel, micTap: () -> Unit = {}, openAppSettings: () -> Unit = {}, removeVoice: (String) -> Unit = {}) = VoiceActions(
            togglePlay = vm::togglePlay,
            seek = vm::seek,
            markAtPlayback = vm::markAtPlayback,
            renameMarker = { m, label -> vm.renameMarker(m.id, label) },
            deleteMarker = { m -> vm.deleteMarker(m.id) },
            micTap = micTap,
            openAppSettings = openAppSettings,
            dismissMicDenied = vm::onMicDeniedDismissed,
            mark = vm::mark,
            done = vm::done,
            cancel = vm::cancel,
            removeVoice = removeVoice,
            errorShown = vm::onErrorShown,
        )
    }
}
