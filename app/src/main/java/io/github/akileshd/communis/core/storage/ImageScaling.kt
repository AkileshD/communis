package io.github.akileshd.communis.core.storage

import kotlin.math.max
import kotlin.math.roundToInt

/** Pure size maths for the import pipeline (DECISIONS.md #64). */
object ImageScaling {
    /** Long edge of every stored image. */
    const val MAX_EDGE = 2560

    data class Size(val width: Int, val height: Int)

    /** Scales [width] x [height] down (never up) so the long edge is at most [maxEdge]. */
    fun fit(width: Int, height: Int, maxEdge: Int = MAX_EDGE): Size {
        require(width > 0 && height > 0 && maxEdge > 0) { "sizes must be positive" }
        val long = max(width, height)
        if (long <= maxEdge) return Size(width, height)
        val scale = maxEdge.toDouble() / long
        return Size(
            width = (width * scale).roundToInt().coerceIn(1, maxEdge),
            height = (height * scale).roundToInt().coerceIn(1, maxEdge),
        )
    }

    /** Largest power-of-two sample size that keeps the long edge at or above [maxEdge]. */
    fun sampleSize(width: Int, height: Int, maxEdge: Int = MAX_EDGE): Int {
        require(width > 0 && height > 0 && maxEdge > 0) { "sizes must be positive" }
        val long = max(width, height)
        var sample = 1
        while (long / (sample * 2) >= maxEdge) sample *= 2
        return sample
    }
}
