package io.github.akileshd.communis.domain.drawing

import io.github.akileshd.communis.domain.model.DrawLimits
import io.github.akileshd.communis.domain.model.Stroke
import kotlin.math.abs
import kotlin.math.atan2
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
            // Cut along the curve as it is painted, not the straight lines between its points.
            val curve = if (near(s, e, reach, aspect)) Smoothing.flatten(s.points, radius / 2, aspect) else null
            if (curve == null || !touches(curve, e, reach, aspect)) {
                out += s
            } else {
                changed = true
                out += split(s, curve, e, reach, aspect)
            }
        }
        return if (changed) out else strokes
    }

    private class Seg(val ax: Float, val ay: Float, val bx: Float, val by: Float)

    /** A quick no: the eraser is nowhere near the stroke's bounds (the curve stays inside them). */
    private fun near(s: Stroke, e: Seg, reach: Float, aspect: Float): Boolean {
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (i in 0 until s.size) {
            val x = s.points[2 * i]
            val y = s.points[2 * i + 1] / aspect
            minX = min(minX, x)
            maxX = max(maxX, x)
            minY = min(minY, y)
            maxY = max(maxY, y)
        }
        return max(e.ax, e.bx) >= minX - reach && min(e.ax, e.bx) <= maxX + reach && max(e.ay, e.by) >= minY - reach && min(e.ay, e.by) <= maxY + reach
    }

    private fun touches(p: FloatArray, e: Seg, reach: Float, aspect: Float): Boolean {
        if (p.size == 2) return pointToSegment(p[0], p[1] / aspect, e) <= reach
        for (i in 0 until p.size / 2 - 1) {
            if (segmentToSegment(Seg(p[2 * i], p[2 * i + 1] / aspect, p[2 * i + 2], p[2 * i + 3] / aspect), e) <= reach) return true
        }
        return false
    }

    /** What is left of [s], whose painted [curve] has points close enough together to be cut anywhere. */
    private fun split(s: Stroke, curve: FloatArray, e: Seg, reach: Float, aspect: Float): List<Stroke> {
        val pieces = mutableListOf<Stroke>()
        var run = ArrayList<Float>()
        fun close() {
            // A lone leftover point would show up as a stray dot.
            if (run.size >= 4) pieces += Stroke(s.color, s.width, run.toFloatArray())
            run = ArrayList()
        }
        for (i in 0 until curve.size / 2) {
            val x = curve[2 * i]
            val y = curve[2 * i + 1]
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

    /**
     * The smoothed curve as points at most [step] apart (in page widths) and closer where it bends,
     * so smoothing them again draws the same curve. The ends are exact.
     */
    fun flatten(points: FloatArray, step: Float, aspect: Float): FloatArray {
        val quads = quads(points)
        val out = ArrayList<Float>(points.size * 2)
        var ax = points[0]
        var ay = points[1]
        out.add(ax)
        out.add(ay)
        for (i in quads.indices step 4) {
            val cx = quads[i]
            val cy = quads[i + 1]
            val bx = quads[i + 2]
            val by = quads[i + 3]
            val length = hypot(cx - ax, (cy - ay) / aspect) + hypot(bx - cx, (by - cy) / aspect)
            val bend = abs(angle(cx - ax, (cy - ay) / aspect, bx - cx, (by - cy) / aspect))
            val parts = max(ceil(length / step).toInt(), ceil(bend / MAX_BEND).toInt()).coerceIn(1, MAX_PARTS)
            for (k in 1..parts) {
                val t = k.toFloat() / parts
                val u = 1 - t
                // The last one exactly, so nothing drifts.
                out.add(if (k == parts) bx else u * u * ax + 2 * u * t * cx + t * t * bx)
                out.add(if (k == parts) by else u * u * ay + 2 * u * t * cy + t * t * by)
            }
            ax = bx
            ay = by
        }
        return out.toFloatArray()
    }

    /** Signed turn from one direction to the next, in radians. */
    private fun angle(ux: Float, uy: Float, vx: Float, vy: Float): Float = atan2(ux * vy - uy * vx, ux * vx + uy * vy)

    private const val MAX_BEND = 0.12f
    private const val MAX_PARTS = 2_000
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
