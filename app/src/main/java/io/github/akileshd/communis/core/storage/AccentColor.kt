package io.github.akileshd.communis.core.storage

/**
 * In-house accent colour for the entry view surround (DECISIONS.md #68, provisional): the
 * average of the most populated colour bucket in a small sample, preferring coloured buckets
 * over near-greys so a photo with a little colour doesn't get a grey surround.
 */
object AccentColor {
    private const val OPAQUE = 0xFF shl 24

    /** [pixels] are ARGB ints; fully transparent pixels are ignored. Returns an opaque ARGB colour. */
    fun fromPixels(pixels: IntArray, fallback: Int): Int {
        val counts = IntArray(BUCKETS)
        val sumR = LongArray(BUCKETS)
        val sumG = LongArray(BUCKETS)
        val sumB = LongArray(BUCKETS)
        val weight = DoubleArray(BUCKETS)
        for (p in pixels) {
            if ((p ushr 24) < MIN_ALPHA) continue
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val bucket = ((r shr 5) shl 6) or ((g shr 5) shl 3) or (b shr 5)
            counts[bucket]++
            sumR[bucket] += r.toLong()
            sumG[bucket] += g.toLong()
            sumB[bucket] += b.toLong()
            val mx = maxOf(r, g, b)
            val mn = minOf(r, g, b)
            val saturation = if (mx == 0) 0.0 else (mx - mn).toDouble() / mx
            // Near-greys still count, but a coloured bucket of similar size wins.
            weight[bucket] += 0.35 + saturation
        }
        var best = -1
        for (i in 0 until BUCKETS) if (counts[i] > 0 && (best < 0 || weight[i] > weight[best])) best = i
        if (best < 0) return fallback or OPAQUE
        val n = counts[best]
        val r = (sumR[best] / n).toInt()
        val g = (sumG[best] / n).toInt()
        val b = (sumB[best] / n).toInt()
        return OPAQUE or (r shl 16) or (g shl 8) or b
    }

    private const val BUCKETS = 512
    private const val MIN_ALPHA = 0x20
}
