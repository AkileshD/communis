package io.github.akileshd.communis.feature.voice.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.common.ApplicationScope
import io.github.akileshd.communis.core.datastore.AppPreferencesRepository
import io.github.akileshd.communis.core.storage.audio.AudioLimits
import io.github.akileshd.communis.core.storage.audio.AudioStore
import io.github.akileshd.communis.core.storage.audio.CommitResult
import io.github.akileshd.communis.domain.model.NewMarker
import io.github.akileshd.communis.domain.model.VoiceNote
import io.github.akileshd.communis.domain.repository.AudioRepository
import io.github.akileshd.communis.feature.voice.data.MicBusyException
import io.github.akileshd.communis.feature.voice.data.MicPermission
import io.github.akileshd.communis.feature.voice.data.MonotonicClock
import io.github.akileshd.communis.feature.voice.data.PlaybackState
import io.github.akileshd.communis.feature.voice.data.VoicePlayback
import io.github.akileshd.communis.feature.voice.data.VoiceRecorder
import io.github.akileshd.communis.feature.voice.data.VoiceRecorderFactory
import io.github.akileshd.communis.feature.voice.domain.MicAccess
import io.github.akileshd.communis.feature.voice.domain.MicAction
import io.github.akileshd.communis.feature.voice.domain.RecordingEffect
import io.github.akileshd.communis.feature.voice.domain.RecordingEvent
import io.github.akileshd.communis.feature.voice.domain.RecordingMachine
import io.github.akileshd.communis.feature.voice.domain.RecordingPhase
import io.github.akileshd.communis.feature.voice.domain.RecordingState
import io.github.akileshd.communis.feature.voice.domain.StopReason
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class VoiceError { MicBusy, RecordingFailed, NothingRecorded }

@Immutable
data class VoiceUiState(
    /** Voice notes named in the body that exist, by audio id. Unknown ids are absent (render as nothing). */
    val notes: Map<String, VoiceNote> = emptyMap(),
    val playback: PlaybackState = PlaybackState(),
    /** Settings → Voice notes; false hides the mic everywhere. */
    val voiceEnabled: Boolean = true,
    /** The recording sheet shows while this is Recording or Stopping. */
    val recording: RecordingState = RecordingState(),
    /** The calm "needs the microphone" line with Open settings. */
    val showMicDenied: Boolean = false,
    val error: VoiceError? = null,
    /** One-shot: a finished recording to place at the cursor; then call [VoiceViewModel.onCommittedConsumed]. */
    val committedAudioId: String? = null,
) {
    val sheetOpen: Boolean get() = recording.phase == RecordingPhase.Recording || recording.phase == RecordingPhase.Stopping
}

/**
 * Voice notes on one screen (editor or entry view, DECISIONS.md #122–#126): the notes in its body,
 * playback (one app-wide player), markers, and in the editor the recording sheet. Recording runs
 * through [RecordingMachine]; stopping and storing happen on the application scope so a note that
 * was stopped by leaving the app is never lost.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class VoiceViewModel @Inject constructor(
    private val audio: AudioRepository,
    private val store: AudioStore,
    private val player: VoicePlayback,
    private val recorders: VoiceRecorderFactory,
    private val clock: MonotonicClock,
    private val prefs: AppPreferencesRepository,
    private val permission: MicPermission,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val machine = RecordingMachine(AudioLimits.MAX_RECORDING_MS, AudioLimits.WARN_BEFORE_END_MS)
    private val ids = MutableStateFlow<List<String>>(emptyList())
    private val local = MutableStateFlow(VoiceUiState())

    private val notes = ids.flatMapLatest { audio.observeNotes(it) }

    val uiState: StateFlow<VoiceUiState> = combine(
        local,
        notes,
        player.state,
        prefs.preferences.map { it.voiceNotesEnabled }.distinctUntilChanged(),
    ) { l, n, p, enabled -> l.copy(notes = n, playback = p, voiceEnabled = enabled) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), VoiceUiState())

    private var recorder: VoiceRecorder? = null
    private var file: File? = null
    private var startedAt = 0L
    private var ticker: Job? = null

    /** The voice ids in the screen's body, in order. */
    fun setBodyVoiceIds(voiceIds: List<String>) {
        ids.value = voiceIds
    }

    // --- Playback and markers ---

    fun togglePlay(audioId: String) = player.toggle(audioId)

    fun seek(audioId: String, positionMs: Long) = player.seek(audioId, positionMs)

    /** Mark while playing (#125): at the player's current position. */
    fun markAtPlayback(audioId: String) {
        val p = player.state.value
        if (p.audioId != audioId) return
        viewModelScope.launch { audio.addMarker(audioId, p.positionMs) }
    }

    fun renameMarker(markerId: String, label: String) {
        viewModelScope.launch { audio.renameMarker(markerId, label) }
    }

    fun deleteMarker(markerId: String) {
        viewModelScope.launch { audio.deleteMarker(markerId) }
    }

    /** The screen stopped (ON_STOP): pause playback, and stop-and-keep a recording (#122). */
    fun onBackground() {
        player.pause()
        dispatch(RecordingEvent.Stop(StopReason.Background))
    }

    // --- Mic and recording ---

    /** What the mic tap should do now; [MicAction.Ask] means the screen launches the system prompt. */
    suspend fun onMicTapped(): MicAction {
        val p = prefs.preferences.first()
        val action = MicAccess.onTap(enabled = p.voiceNotesEnabled, granted = permission.isGranted(), askedBefore = p.micPermissionAsked)
        when (action) {
            MicAction.Record -> startRecording()
            MicAction.ShowDenied -> local.update { it.copy(showMicDenied = true) }
            MicAction.Ask -> prefs.setMicPermissionAsked()
            MicAction.Hidden -> Unit
        }
        return action
    }

    fun onPermissionResult(granted: Boolean) {
        when (MicAccess.afterPrompt(granted)) {
            MicAction.Record -> startRecording()
            else -> local.update { it.copy(showMicDenied = true) }
        }
    }

    fun onMicDeniedDismissed() = local.update { it.copy(showMicDenied = false) }

    private fun startRecording() {
        player.pause()
        local.update { it.copy(showMicDenied = false) }
        dispatch(RecordingEvent.Start)
    }

    fun mark() = dispatch(RecordingEvent.Mark)

    fun done() = dispatch(RecordingEvent.Stop(StopReason.Done))

    /** Only after the user confirmed the discard. */
    fun cancel() = dispatch(RecordingEvent.Cancel)

    fun onCommittedConsumed() = local.update { it.copy(committedAudioId = null) }

    fun onErrorShown() = local.update { it.copy(error = null) }

    private fun dispatch(event: RecordingEvent) {
        val t = machine.reduce(local.value.recording, event)
        local.update { it.copy(recording = t.state) }
        t.effects.forEach(::run)
    }

    private fun run(effect: RecordingEffect) {
        when (effect) {
            RecordingEffect.BeginRecorder -> begin()
            is RecordingEffect.StopAndKeep -> finish(keep = true)
            RecordingEffect.StopAndDiscard -> finish(keep = false)
            RecordingEffect.WarnNearEnd -> Unit // the sheet shows the line from state.nearEnd
        }
    }

    private fun begin() {
        val r = recorders.create()
        val f = store.newRecordingFile()
        try {
            r.start(f)
        } catch (e: MicBusyException) {
            r.release()
            f.delete()
            dispatch(RecordingEvent.Fail)
            local.update { it.copy(error = VoiceError.MicBusy) }
            return
        }
        recorder = r
        file = f
        startedAt = clock.nowMs()
        ticker = viewModelScope.launch {
            while (isActive && local.value.recording.phase == RecordingPhase.Recording) {
                delay(TICK_MS)
                val rec = recorder ?: break
                dispatch(RecordingEvent.Tick(clock.nowMs() - startedAt, rec.maxAmplitude()))
            }
        }
    }

    private fun finish(keep: Boolean) {
        ticker?.cancel()
        val r = recorder ?: return
        val f = file ?: return
        recorder = null
        file = null
        val snapshot = local.value.recording
        appScope.launch {
            val ok = r.stop()
            if (!keep || !ok) {
                f.delete()
                if (keep) local.update { it.copy(error = VoiceError.NothingRecorded) }
                dispatch(RecordingEvent.Committed)
                return@launch
            }
            when (val result = store.commitRecording(f, snapshot.peaks, snapshot.marks.map { NewMarker(it) })) {
                is CommitResult.Saved -> local.update { it.copy(committedAudioId = result.audio.id) }
                CommitResult.Empty -> local.update { it.copy(error = VoiceError.NothingRecorded) }
                is CommitResult.Failed -> local.update { it.copy(error = VoiceError.RecordingFailed) }
            }
            dispatch(RecordingEvent.Committed)
        }
    }

    override fun onCleared() {
        // The screen is gone for good: nowhere to place a note, so a recording in progress is dropped.
        ticker?.cancel()
        recorder?.let { r ->
            recorder = null
            val f = file
            file = null
            appScope.launch {
                r.stop()
                f?.delete()
            }
        }
    }

    private companion object {
        const val TICK_MS = 50L
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
