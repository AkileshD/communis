package io.github.akileshd.communis.core.storage.audio

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

/** What `MediaExtractor` found in a file. */
data class AudioProbe(val trackIndex: Int, val mime: String, val durationUs: Long?, val sampleRate: Int?, val channels: Int?, val trackCount: Int)

/**
 * Platform-only audio work (no library, DECISIONS.md #123): probe with `MediaExtractor`, decode
 * with `MediaCodec`, downmix to mono, resample to 44.1 kHz, encode AAC-LC and write an .m4a with
 * `MediaMuxer`. Only the first audio track is ever selected; other tracks (video, a second audio
 * track) are never read or decoded, and no metadata is copied to the output.
 */
internal object AudioTranscoder {
    private const val TIMEOUT_US = 10_000L
    private const val MAX_IDLE_LOOPS = 3_000 // ≈ 30 s without progress → give up
    private const val ENCODER_CHUNK = 2048 // mono samples per encoder input buffer
    private const val PEAK_WINDOW = 441 // 10 ms at 44.1 kHz

    /** Null if no audio track (or the file can't be parsed). */
    fun probe(file: File): AudioProbe? {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.path)
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (!mime.startsWith("audio/")) continue
                return AudioProbe(
                    trackIndex = i,
                    mime = mime,
                    durationUs = if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) else null,
                    sampleRate = if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) f.getInteger(MediaFormat.KEY_SAMPLE_RATE) else null,
                    channels = if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) f.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else null,
                    trackCount = extractor.trackCount,
                )
            }
            return null
        } catch (e: IOException) {
            return null
        } catch (e: IllegalArgumentException) {
            return null
        } catch (e: IllegalStateException) {
            return null
        } finally {
            extractor.release()
        }
    }

    data class Output(val durationMs: Long, val peaks: List<Int>)

    /** Decodes [probe]'s track of [input] and writes the stored format to [output]. Throws [IOException] on any failure. */
    suspend fun transcode(input: File, probe: AudioProbe, output: File, onProgress: (Float) -> Unit): Output {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        try {
            extractor.setDataSource(input.path)
            extractor.selectTrack(probe.trackIndex)
            val inFormat = extractor.getTrackFormat(probe.trackIndex)
            decoder = try {
                MediaCodec.createDecoderByType(probe.mime)
            } catch (e: IllegalArgumentException) {
                throw IOException("no decoder", e)
            }
            decoder.configure(inFormat, null, null, 0)
            decoder.start()

            val encFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, AudioSpec.SAMPLE_RATE, AudioSpec.CHANNELS).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, AudioSpec.BIT_RATE)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, ENCODER_CHUNK * 2)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            muxer = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            var channels = probe.channels ?: 1
            var rate = probe.sampleRate ?: AudioSpec.SAMPLE_RATE
            var floatPcm = false
            var resampler = MonoResampler(rate, AudioSpec.SAMPLE_RATE)
            val peaks = Waveform.PeakCollector(PEAK_WINDOW)
            var pending = ShortArray(ENCODER_CHUNK * 8)
            var pendingLen = 0
            var samplesQueued = 0L
            var muxTrack = -1
            var extractorDone = false
            var decoderDone = false
            var encoderInputDone = false
            var encoderDone = false
            val info = MediaCodec.BufferInfo()
            var idle = 0
            val totalUs = probe.durationUs?.takeIf { it > 0 }

            while (!encoderDone) {
                coroutineContext.ensureActive()
                var progressed = false

                // 1. Extractor → decoder.
                if (!extractorDone) {
                    val inIndex = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIndex >= 0) {
                        val buf = decoder.getInputBuffer(inIndex) ?: throw IOException("no decoder buffer")
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            extractorDone = true
                        } else {
                            val t = extractor.sampleTime
                            decoder.queueInputBuffer(inIndex, 0, size, t, 0)
                            totalUs?.let { onProgress((t.toDouble() / it).toFloat().coerceIn(0f, 1f)) }
                            extractor.advance()
                        }
                        progressed = true
                    }
                }

                // 2. Decoder → PCM (mono, 44.1 kHz) queue.
                if (!decoderDone) {
                    val outIndex = decoder.dequeueOutputBuffer(info, TIMEOUT_US)
                    when {
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val f = decoder.outputFormat
                            if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            floatPcm = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                                f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                            if (channels !in 1..AudioLimits.MAX_CHANNELS || rate !in AudioLimits.MIN_SAMPLE_RATE..AudioLimits.MAX_SAMPLE_RATE) {
                                throw IOException("unsupported decoded format")
                            }
                            resampler = MonoResampler(rate, AudioSpec.SAMPLE_RATE)
                            progressed = true
                        }
                        outIndex >= 0 -> {
                            val buf = decoder.getOutputBuffer(outIndex) ?: throw IOException("no decoder output")
                            if (info.size > 0) {
                                buf.position(info.offset)
                                buf.limit(info.offset + info.size)
                                val interleaved = readPcm(buf.slice().order(ByteOrder.nativeOrder()), floatPcm)
                                val mono = Downmix.toMono(interleaved, interleaved.size, channels)
                                val resampled = resampler.process(mono)
                                resampled.forEach { peaks.add(it.toInt()) }
                                if (pendingLen + resampled.size > pending.size) {
                                    pending = pending.copyOf(maxOf(pending.size * 2, pendingLen + resampled.size))
                                }
                                resampled.copyInto(pending, pendingLen)
                                pendingLen += resampled.size
                            }
                            decoder.releaseOutputBuffer(outIndex, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) decoderDone = true
                            progressed = true
                        }
                    }
                }

                // 3. PCM queue → encoder (full chunks, or the rest at the end).
                if (!encoderInputDone && (pendingLen >= ENCODER_CHUNK || decoderDone)) {
                    val inIndex = encoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIndex >= 0) {
                        val buf = encoder.getInputBuffer(inIndex) ?: throw IOException("no encoder buffer")
                        buf.clear()
                        val n = minOf(pendingLen, ENCODER_CHUNK, buf.remaining() / 2)
                        val pts = samplesQueued * 1_000_000L / AudioSpec.SAMPLE_RATE
                        if (n == 0 && decoderDone) {
                            encoder.queueInputBuffer(inIndex, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            encoderInputDone = true
                        } else {
                            val bb = buf.order(ByteOrder.nativeOrder())
                            for (i in 0 until n) bb.putShort(pending[i])
                            pending.copyInto(pending, 0, n, pendingLen)
                            pendingLen -= n
                            encoder.queueInputBuffer(inIndex, 0, n * 2, pts, 0)
                            samplesQueued += n
                        }
                        progressed = true
                    }
                }

                // 4. Encoder → muxer.
                val encIndex = encoder.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    encIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (muxTrack >= 0) throw IOException("encoder format changed twice")
                        muxTrack = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        muxerStarted = true
                        progressed = true
                    }
                    encIndex >= 0 -> {
                        val buf = encoder.getOutputBuffer(encIndex) ?: throw IOException("no encoder output")
                        val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (info.size > 0 && !config) {
                            if (!muxerStarted) throw IOException("muxer not started")
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            muxer.writeSampleData(muxTrack, buf, info)
                        }
                        encoder.releaseOutputBuffer(encIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) encoderDone = true
                        progressed = true
                    }
                }

                idle = if (progressed) 0 else idle + 1
                if (idle > MAX_IDLE_LOOPS) throw IOException("codec stalled")
            }
            if (samplesQueued == 0L || !muxerStarted) throw IOException("no audio decoded")
            onProgress(1f)
            return Output(samplesQueued * 1000 / AudioSpec.SAMPLE_RATE, peaks.result())
        } catch (e: IllegalStateException) {
            throw IOException("codec failure", e)
        } catch (e: IllegalArgumentException) {
            throw IOException("codec failure", e)
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            extractor.release()
        }
    }

    private fun readPcm(buf: ByteBuffer, float: Boolean): ShortArray = if (float) {
        val fb = buf.asFloatBuffer()
        ShortArray(fb.remaining()) { (fb.get(it).coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort() }
    } else {
        val sb = buf.asShortBuffer()
        ShortArray(sb.remaining()).also { sb.get(it) }
    }
}
