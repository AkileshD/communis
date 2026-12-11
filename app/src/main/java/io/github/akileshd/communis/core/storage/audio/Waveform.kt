package io.github.akileshd.communis.core.storage.audio

/**
 * Waveforms (ARCHITECTURE.md → Data model): at most [MAX_BUCKETS] amplitudes, 0–255, stored on
 * the `AudioRef`. Pure, so the bucketing is unit-tested.
 */
object Waveform {
    const val MAX_BUCKETS = 128
    private const val TOP = 255

    /**
     * Downsamples [peaks] (any non-negative scale, e.g. `getMaxAmplitude` 0–32767) to at most
     * [buckets] values by taking each bucket's peak, then scales so the loudest is [TOP]. A silent
     * input stays all zero. Fewer peaks than buckets are kept one per bucket.
     */
    fun bucket(peaks: List<Int>, buckets: Int = MAX_BUCKETS): List<Int> {
        if (peaks.isEmpty() || buckets <= 0) return emptyList()
        val n = minOf(buckets, peaks.size)
        val out = IntArray(n)
        for (b in 0 until n) {
            val from = (b.toLong() * peaks.size / n).toInt()
            val to = maxOf(from + 1, ((b + 1).toLong() * peaks.size / n).toInt())
            var max = 0
            for (i in from until to) if (peaks[i] > max) max = peaks[i]
            out[b] = max
        }
        val loudest = out.maxOrNull() ?: 0
        if (loudest <= 0) return out.toList()
        return out.map { ((it.toLong() * TOP + loudest / 2) / loudest).toInt().coerceIn(0, TOP) }
    }

    /** Collects running peaks from PCM without keeping the samples: one peak per [window] samples. */
    class PeakCollector(private val window: Int) {
        private val peaks = ArrayList<Int>()
        private var current = 0
        private var count = 0

        fun add(sample: Int) {
            val a = if (sample < 0) -sample else sample
            if (a > current) current = a
            if (++count == window) flush()
        }

        private fun flush() {
            peaks += current
            current = 0
            count = 0
        }

        fun result(buckets: Int = MAX_BUCKETS): List<Int> {
            if (count > 0) flush()
            return bucket(peaks, buckets)
        }
    }
}

/**
 * Streaming linear resampler for mono 16-bit PCM (shared audio is re-encoded at
 * [AudioSpec.SAMPLE_RATE]). Pure; state carries across [process] calls so chunk edges are seamless.
 */
class MonoResampler(private val fromRate: Int, private val toRate: Int) {
    private val step = fromRate.toDouble() / toRate

    /** Position of the next output sample, relative to this chunk's first sample; -1 is [prev]. */
    private var pos = 0.0
    private var prev: Short = 0

    fun process(input: ShortArray, length: Int = input.size): ShortArray {
        if (fromRate == toRate) return input.copyOf(length)
        if (length == 0) return ShortArray(0)
        val out = ArrayList<Short>((length / step).toInt() + 2)
        while (true) {
            val i = kotlin.math.floor(pos).toInt()
            if (i + 1 >= length) break
            val a = if (i < 0) prev.toDouble() else input[i].toDouble()
            val b = input[i + 1].toDouble()
            out += (a + (b - a) * (pos - i)).toInt().toShort()
            pos += step
        }
        pos -= length
        prev = input[length - 1]
        return out.toShortArray()
    }
}

/** The one stored format (#123). */
object AudioSpec {
    const val MIME = "audio/mp4"
    const val SAMPLE_RATE = 44_100
    const val CHANNELS = 1
    const val BIT_RATE = 64_000
}

/** Interleaved PCM → mono by averaging channels. Pure. */
object Downmix {
    fun toMono(interleaved: ShortArray, length: Int, channels: Int): ShortArray {
        if (channels <= 1) return interleaved.copyOf(length)
        val frames = length / channels
        return ShortArray(frames) { f ->
            var sum = 0
            for (c in 0 until channels) sum += interleaved[f * channels + c]
            (sum / channels).toShort()
        }
    }
}
