package io.github.akileshd.communis.core.storage.drawing

import io.github.akileshd.communis.core.storage.drawing.StrokesCodec.Reason
import io.github.akileshd.communis.core.storage.drawing.StrokesCodec.Result
import io.github.akileshd.communis.domain.model.DrawLimits
import io.github.akileshd.communis.domain.model.DrawPage
import io.github.akileshd.communis.domain.model.DrawingContent
import io.github.akileshd.communis.domain.model.Stroke
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** The `CMDR` strokes file (DECISIONS.md #142): round trips, and every hostile shape refused. */
class StrokesCodecTest {
    private val two = DrawingContent(
        DrawPage.Night,
        listOf(Stroke(2, 0.012f, floatArrayOf(0f, 1f, 0.5f, 0.25f)), Stroke(6, 0.2f, floatArrayOf(0.1f, 0.2f))),
    )

    private fun refused(bytes: ByteArray) = (StrokesCodec.decode(bytes) as Result.Refused).why

    /** The valid file with [edit] applied through an absolute-position buffer. */
    private fun edited(edit: ByteBuffer.() -> Unit) = StrokesCodec.encode(two).also { ByteBuffer.wrap(it).edit() }

    @Test fun roundTripsEveryPageAndAnEmptyDrawing() {
        DrawPage.entries.forEach { page ->
            listOf(two.strokes, emptyList()).forEach { strokes ->
                val c = DrawingContent(page, strokes)
                assertEquals(Result.Ok(c), StrokesCodec.decode(StrokesCodec.encode(c)))
            }
        }
    }

    @Test fun theLayoutIsFixed() {
        val b = StrokesCodec.encode(two)
        assertEquals("CMDR", String(b, 0, 4, Charsets.US_ASCII))
        assertEquals(10 + (10 + 16) + (10 + 8), b.size)
        assertEquals(1, b[4].toInt())
        assertEquals(1, b[5].toInt())
        assertEquals(2, ByteBuffer.wrap(b).getInt(6))
    }

    @Test fun refusesBadHeaders() {
        assertEquals(Reason.BadMagic, refused(edited { put(0, 'X'.code.toByte()) }))
        assertEquals(Reason.BadVersion, refused(edited { put(4, 2) }))
        assertEquals(Reason.BadVersion, refused(edited { put(4, 0) }))
        assertEquals(Reason.BadPage, refused(edited { put(5, 3) }))
        assertEquals(Reason.BadPage, refused(edited { put(5, -1) }))
    }

    @Test fun refusesCountsOverTheLimitsBeforeReadingOn() {
        assertEquals(Reason.TooMany, refused(edited { putInt(6, DrawLimits.MAX_STROKES + 1) }))
        assertEquals(Reason.TooMany, refused(edited { putInt(6, -1) }))
        assertEquals(Reason.TooMany, refused(edited { putInt(6, Int.MAX_VALUE) }))
        val points = 10 + 6
        assertEquals(Reason.TooMany, refused(edited { putInt(points, DrawLimits.MAX_POINTS + 1) }))
        assertEquals(Reason.TooMany, refused(edited { putInt(points, Int.MAX_VALUE) }))
        assertEquals(Reason.TooMany, refused(edited { putInt(points, 0) }))
        assertEquals(Reason.TooMany, refused(edited { putInt(points, -5) }))
    }

    @Test fun refusesValuesOutOfRange() {
        assertEquals(Reason.BadTool, refused(edited { put(10, 1) }))
        assertEquals(Reason.BadColor, refused(edited { put(11, DrawLimits.COLORS.toByte()) }))
        assertEquals(Reason.BadColor, refused(edited { put(11, -1) }))
        listOf(Float.NaN, 0f, -1f, 0.3f, Float.POSITIVE_INFINITY).forEach { assertEquals("$it", Reason.BadWidth, refused(edited { putFloat(12, it) })) }
        listOf(Float.NaN, -0.01f, 1.01f, Float.NEGATIVE_INFINITY).forEach {
            assertEquals("$it", Reason.BadPoint, refused(edited { putFloat(20, it) }))
            assertEquals("$it", Reason.BadPoint, refused(edited { putFloat(32, it) }))
        }
    }

    @Test fun refusesEveryTruncationAndTrailingBytes() {
        val good = StrokesCodec.encode(two)
        for (n in good.indices) assertEquals("cut at $n", Reason.Truncated, refused(good.copyOf(n)))
        assertEquals(Reason.TrailingBytes, refused(good + 0))
        assertEquals(Reason.Truncated, refused(ByteArray(0)))
    }

    @Test fun writesNothingOverTheLimits() {
        val dot = floatArrayOf(0.5f, 0.5f)
        val most = DrawingContent(DrawPage.Paper, List(DrawLimits.MAX_STROKES) { Stroke(0, 0.01f, dot) })
        assertEquals(Result.Ok(most), StrokesCodec.decode(StrokesCodec.encode(most)))
        fun fails(vararg s: Stroke) = assertThrows(IllegalArgumentException::class.java) { StrokesCodec.encode(DrawingContent(DrawPage.Paper, s.toList())) }
        assertThrows(IllegalArgumentException::class.java) { StrokesCodec.encode(most.copy(strokes = most.strokes + Stroke(0, 0.01f, dot))) }
        fails(Stroke(0, 0.01f, FloatArray(2 * (DrawLimits.MAX_POINTS + 1)) { 0.5f }))
        fails(Stroke(0, 0.01f, floatArrayOf()))
        fails(Stroke(0, 0.01f, floatArrayOf(0.1f)))
        fails(Stroke(0, 0.01f, floatArrayOf(0.1f, Float.NaN)))
        fails(Stroke(9, 0.01f, dot))
        fails(Stroke(0, 0.5f, dot))
    }
}
