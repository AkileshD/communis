package io.github.akileshd.communis.feature.voice

import io.github.akileshd.communis.feature.voice.data.MicBusyException
import io.github.akileshd.communis.feature.voice.data.MicPermission
import io.github.akileshd.communis.feature.voice.data.PlaybackState
import io.github.akileshd.communis.feature.voice.data.VoicePlayback
import io.github.akileshd.communis.feature.voice.data.VoiceRecorder
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

class FakeMicPermission(var granted: Boolean = false) : MicPermission {
    var revoked = 0
    override fun isGranted(): Boolean = granted
    override fun revokeOnKill() {
        revoked++
    }
}

class FakeVoiceRecorder(private val busy: Boolean = false, private val stopOk: Boolean = true) : VoiceRecorder {
    var startedWith: File? = null
    var stopped = 0
    var released = 0
    var amplitude = 1000

    override fun start(file: File) {
        if (busy) throw MicBusyException()
        startedWith = file
    }

    override fun maxAmplitude(): Int = amplitude
    override fun stop(): Boolean {
        stopped++
        return stopOk
    }

    override fun release() {
        released++
    }
}

class FakeVoicePlayback : VoicePlayback {
    override val state = MutableStateFlow(PlaybackState())
    var pauses = 0
    override fun toggle(audioId: String) {
        val s = state.value
        state.value = if (s.audioId == audioId) s.copy(playing = !s.playing) else PlaybackState(audioId, 0, 10_000, playing = true)
    }

    override fun seek(audioId: String, positionMs: Long) {
        state.value = state.value.copy(audioId = audioId, positionMs = positionMs)
    }

    override fun pause() {
        pauses++
        state.value = state.value.copy(playing = false)
    }

    override fun release() = Unit
}
