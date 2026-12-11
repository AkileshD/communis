package io.github.akileshd.communis.core.storage.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Waveform bucketing, resampling and downmix (DECISIONS.md #123). */
class WaveformTest {
    @Test fun emptyAndSilent() {
        assertEquals(emptyList<Int>(), Waveform.bucket(emptyList()))
        assertEquals(List(4) { 0 }, Waveform.bucket(List(4) { 0 }))
    }

    @Test fun fewerPeaksThanBucketsKeepOnePerBucketScaledTo255() {
        assertEquals(listOf(0, 128, 255), Waveform.bucket(listOf(0, 1000, 2000)))
    }

    @Test fun manyPeaksTakeEachBucketsPeak() {
        val peaks = List(1000) { if (it == 10) 32767 else it % 7 }
        val out = Waveform.bucket(peaks, 128)
        assertEquals(128, out.size)
        assertEquals(255, out[1])
        assertTrue(out.all { it in 0..255 })
        assertEquals(255, out.max())
    }

    @Test fun unevenSplitsCoverEveryPeak() {
        val peaks = List(130) { 1 } + listOf(9)
        assertEquals(255, Waveform.bucket(peaks, 128).last())
    }

    @Test fun peakCollectorUsesAbsoluteValuesAndFlushesTheRest() {
        val c = Waveform.PeakCollector(window = 3)
        listOf(1, -10, 2, 5, 0).forEach(c::add)
        assertEquals(listOf(255, 128), c.result())
    }

    @Test fun resamplerSameRateCopies() {
        val r = MonoResampler(44_100, 44_100)
        assertArrayEquals(shortArrayOf(1, 2), r.process(shortArrayOf(1, 2, 3), 2))
    }

    @Test fun resamplerDoublesAndHalvesLength() {
        val up = MonoResampler(22_050, 44_100)
        val input = ShortArray(1000) { (it * 10).toShort() }
        val out = up.process(input)
        assertTrue(out.size in 1996..2000)
        assertEquals(5.toShort(), out[1]) // interpolated halfway between 0 and 10
        val down = MonoResampler(88_200, 44_100)
        assertTrue(down.process(input).size in 499..501)
    }

    @Test fun resamplerIsSeamlessAcrossChunks() {
        val input = ShortArray(4000) { (it % 400 * 50).toShort() }
        val whole = MonoResampler(48_000, 44_100).process(input)
        val chunked = MonoResampler(48_000, 44_100).let { r ->
            input.toList().chunked(333).flatMap { r.process(it.toShortArray()).toList() }
        }
        // Chunking only changes how many samples are pending at the end, not their values.
        assertTrue(kotlin.math.abs(whole.size - chunked.size) <= 1)
        val n = minOf(whole.size, chunked.size)
        for (i in 0 until n) assertTrue("sample $i", kotlin.math.abs(whole[i] - chunked[i]) <= 1)
    }

    @Test fun downmixAveragesChannels() {
        assertArrayEquals(shortArrayOf(15, -5), Downmix.toMono(shortArrayOf(10, 20, -10, 0), 4, 2))
        assertArrayEquals(shortArrayOf(1, 2), Downmix.toMono(shortArrayOf(1, 2, 3), 2, 1))
        assertArrayEquals(shortArrayOf(2), Downmix.toMono(shortArrayOf(1, 2, 3, 9), 3, 3))
    }
}
