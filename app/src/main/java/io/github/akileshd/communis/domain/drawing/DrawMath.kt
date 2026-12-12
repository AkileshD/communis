package io.github.akileshd.communis.domain.drawing

import io.github.akileshd.communis.domain.model.DrawLimits
import io.github.akileshd.communis.domain.model.Stroke
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Page coordinates (DECISIONS.md #142): pixels ↔ fractions of the page, always inside it. */
object PageMath {
    fun toPage(px: Float, size: Float): Float = if (size <= 0f || px.isNaN()) 0f else (px / size).coerceIn(0f, 1f)

    fun toPixels(fraction: Float, size: Float): Float = fraction * size
}

/**
 * Splits strokes where the eraser touches them (#143): what it passes over goes, the rest stays as
 * separate strokes. Distances are measured in page widths ([aspect] = width / height), so the eraser
 * is round on any page. [radius] is a fraction of the page width; a stroke is touched when the
 * eraser reaches its painted edge, not only its centre line.
 */
object Eraser {
    /**
     * One eraser movement from (x0, y0) to (x1, y1), in page fractions. Untouched strokes come
     * back as the same instances; the same list comes back if nothing was touched.
     */
    fun erase(strokes: List<Stroke>, x0: Float, y0: Float, x1: Float, y1: Float, radius: Float, aspect: Float): List<Stroke> {
        val e = Seg(x0, y0 / aspect, x1, y1 / aspect)
        var changed = false
        val out = ArrayList<Stroke>(strokes.size)
        strokes.forEach { s ->
            val reach = radius + s.width / 2
            if (!touches(s, e, reach, aspect)) {
                out += s
            } else {
                changed = true
                out += split(s, e, reach, radius / 2, aspect)
            }
        }
        return if (changed) out else strokes
    }

    private class Seg(val ax: Float, val ay: Float, val bx: Float, val by: Float)

    private fun touches(s: Stroke, e: Seg, reach: Float, aspect: Float): Boolean {
        val p = s.points
        if (s.size == 1) return pointToSegment(p[0], p[1] / aspect, e) <= reach
        for (i in 0 until s.size - 1) {
            val seg = Seg(p[2 * i], p[2 * i + 1] / aspect, p[2 * i + 2], p[2 * i + 3] / aspect)
            if (max(seg.ax, seg.bx) + reach < min(e.ax, e.bx) || min(seg.ax, seg.bx) - reach > max(e.ax, e.bx)) continue
            if (segmentToSegment(seg, e) <= reach) return true
        }
        return false
    }

    private fun split(s: Stroke, e: Seg, reach: Float, step: Float, aspect: Float): List<Stroke> {
        if (s.size == 1) return emptyList()
        val dense = densify(s.points, step, aspect)
        val pieces = mutableListOf<Stroke>()
        var run = ArrayList<Float>()
        fun close() {
            // A lone leftover point would show up as a stray dot.
            if (run.size >= 4) pieces += Stroke(s.color, s.width, run.toFloatArray())
            run = ArrayList()
        }
        for (i in 0 until dense.size / 2) {
            val x = dense[2 * i]
            val y = dense[2 * i + 1]
            if (pointToSegment(x, y / aspect, e) <= reach) {
                close()
            } else {
                run.add(x)
                run.add(y)
            }
        }
        close()
        return pieces
    }

    /** Adds points so none are further apart than [step]: long straight segments can be cut in the middle. */
    private fun densify(p: FloatArray, step: Float, aspect: Float): FloatArray {
        val out = ArrayList<Float>(p.size * 2)
        out.add(p[0])
        out.add(p[1])
        for (i in 1 until p.size / 2) {
            val ax = p[2 * i - 2]
            val ay = p[2 * i - 1]
            val bx = p[2 * i]
            val by = p[2 * i + 1]
            val parts = ceil(hypot(bx - ax, (by - ay) / aspect) / step).toInt().coerceIn(1, MAX_PARTS)
            for (k in 1..parts) {
                val t = k.toFloat() / parts
                // The last one exactly, so nothing drifts.
                out.add(if (k == parts) bx else ax + (bx - ax) * t)
                out.add(if (k == parts) by else ay + (by - ay) * t)
            }
        }
        return out.toFloatArray()
    }

    private fun pointToSegment(px: Float, py: Float, s: Seg): Float {
        val dx = s.bx - s.ax
        val dy = s.by - s.ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0f) 0f else (((px - s.ax) * dx + (py - s.ay) * dy) / len2).coerceIn(0f, 1f)
        return hypot(px - (s.ax + t * dx), py - (s.ay + t * dy))
    }

    private fun segmentToSegment(a: Seg, b: Seg): Float {
        if (cross(a, b)) return 0f
        return minOf(pointToSegment(a.ax, a.ay, b), pointToSegment(a.bx, a.by, b), pointToSegment(b.ax, b.ay, a), pointToSegment(b.bx, b.by, a))
    }

    private fun cross(a: Seg, b: Seg): Boolean {
        fun side(s: Seg, x: Float, y: Float) = (s.bx - s.ax) * (y - s.ay) - (s.by - s.ay) * (x - s.ax)
        return side(a, b.ax, b.ay) * side(a, b.bx, b.by) < 0 && side(b, a.ax, a.ay) * side(b, a.bx, a.by) < 0
    }

    private const val MAX_PARTS = 2_000
}

/**
 * Smooths a stroke with quadratic curves (#143): each inner point is a control point and the curve
 * passes through the midpoints between neighbours, so corners round off and the ends stay put.
 */
object Smoothing {
    /** Curves as control x, control y, end x, end y; the path starts at the first point. Empty for a dot. */
    fun quads(points: FloatArray): FloatArray {
        val n = points.size / 2
        if (n < 2) return FloatArray(0)
        if (n == 2) return floatArrayOf((points[0] + points[2]) / 2, (points[1] + points[3]) / 2, points[2], points[3])
        val out = FloatArray((n - 2) * 4)
        for (i in 1..n - 2) {
            val last = i == n - 2
            val o = (i - 1) * 4
            out[o] = points[2 * i]
            out[o + 1] = points[2 * i + 1]
            out[o + 2] = if (last) points[2 * i + 2] else (points[2 * i] + points[2 * i + 2]) / 2
            out[o + 3] = if (last) points[2 * i + 3] else (points[2 * i + 1] + points[2 * i + 3]) / 2
        }
        return out
    }
}

/** Undo and redo of whole strokes lists, up to [MAX_STEPS] back (#143). Immutable. */
class DrawHistory private constructor(
    private val past: List<List<Stroke>>,
    val current: List<Stroke>,
    private val future: List<List<Stroke>>,
) {
    constructor(start: List<Stroke> = emptyList()) : this(emptyList(), start, emptyList())

    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    /** A new step; whatever could be redone is gone. Unchanged or over the limits: no step. */
    fun push(next: List<Stroke>): DrawHistory =
        if (next === current || next == current || !DrawLimits.fits(next)) this else DrawHistory((past + listOf(current)).takeLast(MAX_STEPS), next, emptyList())

    fun undo(): DrawHistory = if (!canUndo) this else DrawHistory(past.dropLast(1), past.last(), listOf(current) + future)

    fun redo(): DrawHistory = if (!canRedo) this else DrawHistory(past + listOf(current), future.first(), future.drop(1))

    companion object {
        const val MAX_STEPS = 100
    }
}
