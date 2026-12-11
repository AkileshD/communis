package io.github.akileshd.communis.feature.voice.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.core.common.ApplicationScope
import io.github.akileshd.communis.core.storage.audio.AudioStore
import java.io.FileInputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** What is playing. [audioId] null = nothing loaded. */
data class PlaybackState(
    val audioId: String? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val playing: Boolean = false,
    /** The file could not be played. */
    val error: Boolean = false,
)

/** Playback of voice notes, behind an interface so ViewModels are tested with a fake. */
interface VoicePlayback {
    val state: StateFlow<PlaybackState>
    fun toggle(audioId: String)
    fun seek(audioId: String, positionMs: Long)
    fun pause()
    fun release()
}

/**
 * One `MediaPlayer` for the whole app (DECISIONS.md #133): opened from a file descriptor of our
 * own file, audio focus requested on play and abandoned on pause, paused on focus loss and when
 * headphones unplug (`ACTION_AUDIO_BECOMING_NOISY`, a not-exported receiver registered only while
 * playing). Screens pause it on `ON_STOP`.
 */
@Singleton
class VoicePlayer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: AudioStore,
    @ApplicationScope private val scope: CoroutineScope,
) : VoicePlayback {
    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var ticker: Job? = null
    private var noisyRegistered = false
    private val audioManager: AudioManager? get() = context.getSystemService(AudioManager::class.java)

    private val focusRequest: AudioFocusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause()
            }
            .build()
    }

    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) pause()
        }
    }

    override fun toggle(audioId: String) {
        val s = _state.value
        if (s.audioId == audioId && s.playing) pause() else play(audioId)
    }

    private fun play(audioId: String) {
        val p = ensureLoaded(audioId) ?: return
        if (audioManager?.requestAudioFocus(focusRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        if (p.currentPosition >= p.duration - END_SLACK_MS) p.seekTo(0)
        p.start()
        registerNoisy()
        _state.update { it.copy(playing = true, positionMs = p.currentPosition.toLong()) }
        startTicker()
    }

    override fun seek(audioId: String, positionMs: Long) {
        val p = ensureLoaded(audioId) ?: return
        val to = positionMs.coerceIn(0, p.duration.toLong())
        p.seekTo(to.toInt())
        _state.update { it.copy(positionMs = to) }
    }

    override fun pause() {
        val p = player
        if (p != null && _state.value.playing) {
            runCatchingState { p.pause() }
            _state.update { it.copy(playing = false, positionMs = p.currentPosition.toLong()) }
        }
        ticker?.cancel()
        unregisterNoisy()
        audioManager?.abandonAudioFocusRequest(focusRequest)
    }

    override fun release() {
        pause()
        player?.release()
        player = null
        _state.value = PlaybackState()
    }

    /** The loaded player for [audioId], loading it (and dropping any other) if needed. */
    private fun ensureLoaded(audioId: String): MediaPlayer? {
        if (_state.value.audioId == audioId && player != null) return player
        release()
        val p = MediaPlayer()
        return try {
            FileInputStream(store.fileFor(audioId)).use { input -> p.setDataSource(input.fd) }
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            p.prepare()
            p.setOnCompletionListener {
                ticker?.cancel()
                unregisterNoisy()
                audioManager?.abandonAudioFocusRequest(focusRequest)
                _state.update { s -> s.copy(playing = false, positionMs = s.durationMs) }
            }
            player = p
            _state.value = PlaybackState(audioId = audioId, durationMs = p.duration.toLong())
            p
        } catch (e: IOException) {
            p.release()
            _state.value = PlaybackState(audioId = audioId, error = true)
            null
        } catch (e: IllegalArgumentException) {
            p.release()
            _state.value = PlaybackState(audioId = audioId, error = true)
            null
        } catch (e: IllegalStateException) {
            p.release()
            _state.value = PlaybackState(audioId = audioId, error = true)
            null
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val p = player ?: break
                runCatchingState { _state.update { it.copy(positionMs = p.currentPosition.toLong()) } }
                delay(TICK_MS)
            }
        }
    }

    private fun registerNoisy() {
        if (noisyRegistered) return
        ContextCompat.registerReceiver(context, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
        noisyRegistered = true
    }

    private fun unregisterNoisy() {
        if (!noisyRegistered) return
        context.unregisterReceiver(noisy)
        noisyRegistered = false
    }

    /** MediaPlayer throws IllegalStateException in odd states; playback just stops updating then. */
    private inline fun runCatchingState(block: () -> Unit) {
        try {
            block()
        } catch (e: IllegalStateException) {
            _state.update { it.copy(playing = false) }
        }
    }

    private companion object {
        const val TICK_MS = 50L
        const val END_SLACK_MS = 100
    }
}
