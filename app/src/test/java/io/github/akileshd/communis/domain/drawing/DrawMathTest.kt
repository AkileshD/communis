package io.github.akileshd.communis.domain.drawing

import io.github.akileshd.communis.domain.model.DrawLimits
import io.github.akileshd.communis.domain.model.Stroke
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Page coordinates, the splitting eraser, smoothing and undo/redo (DECISIONS.md #142, #143). */
class DrawMathTest {
    private fun line(vararg p: Float, color: Int = 3) = Stroke(color, 0.01f, p)

    @Test fun pageCoordinatesRoundTripAndStayInside() {
        assertEquals(0.25f, PageMath.toPage(270f, 1080f), 1e-6f)
        assertEquals(270f, PageMath.toPixels(PageMath.toPage(270f, 1080f), 1080f), 1e-3f)
        assertEquals(0f, PageMath.toPage(-50f, 1080f), 0f)
        assertEquals(1f, PageMath.toPage(5000f, 1080f), 0f)
        assertEquals(0f, PageMath.toPage(10f, 0f), 0f)
        assertEquals(0f, PageMath.toPage(Float.NaN, 100f), 0f)
    }

    @Test fun erasingTheMiddleSplitsAStrokeInTwo() {
        // Two far-apart points: the cut falls between them, where no point was stored.
        val s = line(0.1f, 0.5f, 0.9f, 0.5f)
        val left = Eraser.erase(listOf(s), 0.5f, 0.4f, 0.5f, 0.6f, radius = 0.05f, aspect = 1f)
        assertEquals(2, left.size)
        val (a, b) = left
        assertEquals(0.1f, a.points.first(), 0f)
        assertEquals(0.9f, b.points[b.points.size - 2], 0f)
        assertTrue(a.points.filterIndexed { i, _ -> i % 2 == 0 }.max() < 0.45f)
        assertTrue(b.points.filterIndexed { i, _ -> i % 2 == 0 }.min() > 0.55f)
        assertTrue(left.all { it.color == s.color && it.width == s.width })
    }

    @Test fun untouchedStrokesAreTheSameInstances() {
        val far = line(0.1f, 0.9f, 0.9f, 0.9f)
        val hit = line(0.1f, 0.1f, 0.9f, 0.1f)
        val strokes = listOf(far, hit)
        assertSame(strokes, Eraser.erase(strokes, 0.5f, 0.5f, 0.6f, 0.5f, 0.02f, 1f))
        val left = Eraser.erase(strokes, 0.5f, 0.1f, 0.5f, 0.1f, 0.02f, 1f)
        assertSame(far, left[0])
        assertEquals(3, left.size)
    }

    @Test fun erasingAnEndShortensAndCoveringRemoves() {
        val s = line(0.1f, 0.5f, 0.5f, 0.5f)
        val shorter = Eraser.erase(listOf(s), 0.5f, 0.5f, 0.5f, 0.5f, 0.05f, 1f).single()
        assertEquals(0.1f, shorter.points.first(), 0f)
        assertTrue(shorter.points[shorter.points.size - 2] < 0.46f)
        assertTrue(Eraser.erase(listOf(s), 0.1f, 0.5f, 0.5f, 0.5f, 0.05f, 1f).isEmpty())
        val dot = line(0.5f, 0.5f)
        assertTrue(Eraser.erase(listOf(dot), 0.51f, 0.5f, 0.51f, 0.5f, 0.05f, 1f).isEmpty())
        assertEquals(1, Eraser.erase(listOf(dot), 0.7f, 0.5f, 0.7f, 0.5f, 0.05f, 1f).size)
    }

    @Test fun aFastEraserSwipeCutsWhatItCrosses() {
        // The movement's two ends are far from the stroke; only the path between them crosses it.
        val s = line(0.1f, 0.5f, 0.9f, 0.5f)
        assertEquals(2, Eraser.erase(listOf(s), 0.5f, 0.1f, 0.5f, 0.9f, 0.01f, 1f).size)
    }

    @Test fun theEraserIsRoundOnATallPageAndReachesPaintedEdges() {
        // 3:4 page: 0.04 of the height is 0.053 page widths.
        val s = line(0.1f, 0.5f, 0.9f, 0.5f)
        assertEquals(1, Eraser.erase(listOf(s), 0.5f, 0.54f, 0.5f, 0.54f, 0.045f, 0.75f).size)
        assertEquals(2, Eraser.erase(listOf(s), 0.5f, 0.54f, 0.5f, 0.54f, 0.05f, 0.75f).size)
        val wide = Stroke(0, 0.1f, s.points)
        assertEquals(2, Eraser.erase(listOf(wide), 0.5f, 0.56f, 0.5f, 0.56f, 0.02f, 1f).size)
    }

    @Test fun whatIsLeftOfACurveKeepsItsShape() {
        // A coarse circle (20 points), cut at the top. The rest must still lie on the painted curve and stay round.
        val circle = FloatArray(42) { i -> (0.5 + 0.25 * (if (i % 2 == 0) Math.cos(i / 2 * Math.PI / 10) else Math.sin(i / 2 * Math.PI / 10))).toFloat() }
        val before = Smoothing.flatten(circle, 0.0005f, 1f).toList().chunked(2)
        val left = Eraser.erase(listOf(Stroke(0, 0.01f, circle)), 0.5f, 0.2f, 0.5f, 0.3f, 0.025f, 1f)
        assertEquals(2, left.size)
        left.forEach { piece ->
            val again = Smoothing.flatten(piece.points, 0.005f, 1f).toList().chunked(2)
            again.forEach { (x, y) -> assertTrue(before.minOf { (a, b) -> Math.hypot((x - a).toDouble(), (y - b).toDouble()) } < 0.0015) }
            val p = piece.points.toList().chunked(2)
            p.windowed(3).forEach { (a, b, c) ->
                val turn = Math.atan2(((b[0] - a[0]) * (c[1] - b[1]) - (b[1] - a[1]) * (c[0] - b[0])).toDouble(), ((b[0] - a[0]) * (c[0] - b[0]) + (b[1] - a[1]) * (c[1] - b[1])).toDouble())
                assertTrue("corner of $turn", Math.abs(turn) < 0.2)
            }
        }
    }

    @Test fun flatteningIsFineEnoughAndKeepsTheEnds() {
        val f = Smoothing.flatten(floatArrayOf(0f, 0f, 0.5f, 1f, 1f, 0f), 0.02f, 0.75f)
        assertEquals(listOf(0f, 0f), f.take(2))
        assertEquals(listOf(1f, 0f), f.takeLast(2))
        f.toList().chunked(2).zipWithNext { (ax, ay), (bx, by) -> assertTrue(Math.hypot((bx - ax).toDouble(), (by - ay) / 0.75) <= 0.041) }
        assertArrayEquals(floatArrayOf(0.4f, 0.4f), Smoothing.flatten(floatArrayOf(0.4f, 0.4f), 0.02f, 1f), 0f)
    }

    @Test fun smoothingKeepsTheEndsAndPassesThroughMidpoints() {
        assertEquals(0, Smoothing.quads(floatArrayOf(0.5f, 0.5f)).size)
        assertArrayEquals(floatArrayOf(0.5f, 0f, 1f, 0f), Smoothing.quads(floatArrayOf(0f, 0f, 1f, 0f)), 1e-6f)
        val q = Smoothing.quads(floatArrayOf(0f, 0f, 0.2f, 0.4f, 0.6f, 0.4f, 1f, 0f))
        assertArrayEquals(floatArrayOf(0.2f, 0.4f, 0.4f, 0.4f, 0.6f, 0.4f, 1f, 0f), q, 1e-6f)
    }

    @Test fun undoAndRedoWalkTheStepsAndANewStrokeDropsRedo() {
        val a = listOf(line(0f, 0f))
        val b = a + line(1f, 1f)
        var h = DrawHistory().push(a).push(b)
        assertFalse(h.canRedo)
        h = h.undo()
        assertEquals(a, h.current)
        h = h.undo()
        assertEquals(emptyList<Stroke>(), h.current)
        assertFalse(h.canUndo)
        assertSame(h, h.undo())
        h = h.redo()
        assertEquals(a, h.current)
        h = h.push(listOf(line(0.3f, 0.3f)))
        assertFalse(h.canRedo)
        assertSame(h, h.redo())
        assertSame(h, h.push(h.current))
    }

    @Test fun historyKeepsAHundredStepsAndRefusesOverfullDrawings() {
        var h = DrawHistory()
        repeat(150) { h = h.push(List(it + 1) { line(0.1f, 0.1f) }) }
        var back = 0
        while (h.canUndo) {
            h = h.undo()
            back++
        }
        assertEquals(DrawHistory.MAX_STEPS, back)
        assertEquals(50, h.current.size)
        assertSame(h, h.push(List(DrawLimits.MAX_STROKES + 1) { line(0.1f, 0.1f) }))
    }
}
