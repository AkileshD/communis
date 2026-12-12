package io.github.akileshd.communis.core.storage.drawing

import io.github.akileshd.communis.domain.model.DrawLimits
import io.github.akileshd.communis.domain.model.DrawPage
import io.github.akileshd.communis.domain.model.DrawingContent
import io.github.akileshd.communis.domain.model.Stroke
import java.nio.ByteBuffer

/**
 * The strokes file (DECISIONS.md #142, #150), big-endian:
 * ```
 * "CMDR" | u8 version = 1 | u8 page (0 paper, 1 night, 2 image) | u32 stroke count
 * per stroke: u8 tool (0 = brush) | u8 colour index | f32 width | u32 point count | f32 x, f32 y …
 * ```
 * The parser is strict because backups bring in files from outside: any wrong, missing, extra or
 * out-of-range byte refuses the whole file, and counts are checked before anything is allocated.
 */
object StrokesCodec {
    private val MAGIC = "CMDR".toByteArray(Charsets.US_ASCII)
    private const val VERSION = 1
    private const val HEADER = 4 + 1 + 1 + 4
    private const val STROKE_HEADER = 1 + 1 + 4 + 4
    private const val POINT = 8
    private const val TOOL_BRUSH = 0
    private const val BYTE = 0xFF

    /** No valid file is larger; check before reading one into memory. */
    const val MAX_BYTES = HEADER + DrawLimits.MAX_STROKES * STROKE_HEADER + DrawLimits.MAX_POINTS * POINT

    sealed interface Result {
        data class Ok(val content: DrawingContent) : Result
        data class Refused(val why: Reason) : Result
    }

    enum class Reason { BadMagic, BadVersion, BadPage, BadTool, BadColor, BadWidth, BadPoint, TooMany, Truncated, TrailingBytes }

    fun encode(content: DrawingContent): ByteArray {
        val strokes = content.strokes
        require(DrawLimits.fits(strokes)) { "drawing over its limits" }
        val out = ByteBuffer.allocate(HEADER + strokes.sumOf { STROKE_HEADER + it.size * POINT })
        out.put(MAGIC).put(VERSION.toByte()).put(content.page.ordinal.toByte()).putInt(strokes.size)
        strokes.forEach { s ->
            require(s.points.isNotEmpty() && s.points.size % 2 == 0) { "a stroke needs whole points" }
            require(s.color in 0 until DrawLimits.COLORS && validWidth(s.width) && s.points.all(::validCoordinate)) { "stroke value out of range" }
            out.put(TOOL_BRUSH.toByte()).put(s.color.toByte()).putFloat(s.width).putInt(s.size)
            s.points.forEach { out.putFloat(it) }
        }
        return out.array()
    }

    fun decode(bytes: ByteArray): Result {
        val b = ByteBuffer.wrap(bytes)
        if (b.remaining() < MAGIC.size) return Result.Refused(Reason.Truncated)
        if (MAGIC.any { it != b.get() }) return Result.Refused(Reason.BadMagic)
        if (b.remaining() < HEADER - MAGIC.size) return Result.Refused(Reason.Truncated)
        if (b.get().toInt() != VERSION) return Result.Refused(Reason.BadVersion)
        val page = DrawPage.entries.getOrNull(b.get().toInt() and BYTE) ?: return Result.Refused(Reason.BadPage)
        val count = b.getInt()
        if (count !in 0..DrawLimits.MAX_STROKES) return Result.Refused(Reason.TooMany)
        val strokes = ArrayList<Stroke>(count)
        var total = 0
        repeat(count) {
            if (b.remaining() < STROKE_HEADER) return Result.Refused(Reason.Truncated)
            if (b.get().toInt() != TOOL_BRUSH) return Result.Refused(Reason.BadTool)
            val color = b.get().toInt() and BYTE
            if (color >= DrawLimits.COLORS) return Result.Refused(Reason.BadColor)
            val width = b.getFloat()
            if (!validWidth(width)) return Result.Refused(Reason.BadWidth)
            val n = b.getInt()
            // Compared without adding first, so a huge count can't overflow.
            if (n < 1 || n > DrawLimits.MAX_POINTS - total) return Result.Refused(Reason.TooMany)
            total += n
            if (b.remaining() < n * POINT) return Result.Refused(Reason.Truncated)
            val points = FloatArray(n * 2) { b.getFloat() }
            if (!points.all(::validCoordinate)) return Result.Refused(Reason.BadPoint)
            strokes += Stroke(color, width, points)
        }
        if (b.hasRemaining()) return Result.Refused(Reason.TrailingBytes)
        return Result.Ok(DrawingContent(page, strokes))
    }

    // Range checks are false for NaN and infinities.
    private fun validCoordinate(v: Float) = v in 0f..1f
    private fun validWidth(v: Float) = v in DrawLimits.MIN_WIDTH..DrawLimits.MAX_WIDTH
}
