package io.github.akileshd.communis.feature.voice.data

import android.content.Context
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.core.storage.audio.AudioSpec
import java.io.File
import java.io.IOException
import javax.inject.Inject

/** The microphone, behind an interface so the recording flow is tested with a fake. */
interface VoiceRecorder {
    /** Starts writing to [file]. Throws [MicBusyException] when the mic can't be used now. */
    fun start(file: File)

    /** Peak amplitude since the last call (0–32767). */
    fun maxAmplitude(): Int

    /** Stops; false if nothing usable was written (stopped too soon). */
    fun stop(): Boolean

    fun release()
}

class MicBusyException(cause: Throwable? = null) : IOException("microphone busy", cause)

fun interface VoiceRecorderFactory {
    fun create(): VoiceRecorder
}

/** Monotonic milliseconds (elapsed realtime), injected so tests can drive time. */
fun interface MonotonicClock {
    fun nowMs(): Long
}

class SystemMonotonicClock @Inject constructor() : MonotonicClock {
    override fun nowMs(): Long = SystemClock.elapsedRealtime()
}

/**
 * Platform `MediaRecorder` (DECISIONS.md #123, #133): MIC, MPEG-4/AAC-LC, mono, 44.1 kHz, 64 kbps.
 * A call in progress (or a failed start) is reported as [MicBusyException], never a crash.
 */
class AndroidVoiceRecorder(private val context: Context) : VoiceRecorder {
    private var recorder: MediaRecorder? = null

    override fun start(file: File) {
        val audio = context.getSystemService(AudioManager::class.java)
        val mode = audio?.mode
        if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION) throw MicBusyException()
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else legacyRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(AudioSpec.CHANNELS)
            r.setAudioSamplingRate(AudioSpec.SAMPLE_RATE)
            r.setAudioEncodingBitRate(AudioSpec.BIT_RATE)
            r.setOutputFile(file.path)
            r.prepare()
            r.start()
            recorder = r
        } catch (e: IOException) {
            r.release()
            throw MicBusyException(e)
        } catch (e: RuntimeException) {
            // IllegalStateException / RuntimeException("start failed"): another app holds the mic.
            r.release()
            throw MicBusyException(e)
        }
    }

    @Suppress("DEPRECATION")
    private fun legacyRecorder() = MediaRecorder()

    override fun maxAmplitude(): Int = try {
        recorder?.maxAmplitude ?: 0
    } catch (e: IllegalStateException) {
        0
    }

    override fun stop(): Boolean {
        val r = recorder ?: return false
        recorder = null
        return try {
            r.stop()
            true
        } catch (e: RuntimeException) {
            // Thrown when stop() follows start() too closely: no valid audio was written.
            false
        } finally {
            r.release()
        }
    }

    override fun release() {
        recorder?.release()
        recorder = null
    }
}

class AndroidVoiceRecorderFactory @Inject constructor(@ApplicationContext private val context: Context) : VoiceRecorderFactory {
    override fun create(): VoiceRecorder = AndroidVoiceRecorder(context)
}
