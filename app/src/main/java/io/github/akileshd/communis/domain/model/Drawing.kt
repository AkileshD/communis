package io.github.akileshd.communis.domain.model

import java.time.Instant

/**
 * One brush stroke (DECISIONS.md #142). [points] are x, y pairs as fractions (0–1) of the page's
 * width and height; [width] is a fraction of the page's width; [color] is an index into the fixed
 * drawing colours. Immutable by convention: never write to [points].
 */
class Stroke(val color: Int, val width: Float, val points: FloatArray) {
    val size: Int get() = points.size / 2

    override fun equals(other: Any?): Boolean =
        this === other || other is Stroke && color == other.color && width == other.width && points.contentEquals(other.points)

    override fun hashCode(): Int = (color * 31 + width.hashCode()) * 31 + points.contentHashCode()
}

/** What a drawing is drawn on. Stored with the strokes, so a page keeps its colour in either theme. */
enum class DrawPage { Paper, Night, Image }

data class DrawingContent(val page: DrawPage, val strokes: List<Stroke>)

/** Limits of one drawing (#142): enforced while drawing, when writing and when reading a file. */
object DrawLimits {
    const val MAX_STROKES = 5_000
    const val MAX_POINTS = 200_000
    const val COLORS = 7
    const val MIN_WIDTH = 0.001f
    const val MAX_WIDTH = 0.2f

    /** A blank page is 3:4. */
    const val BLANK_ASPECT = 0.75f

    fun fits(strokes: List<Stroke>): Boolean = strokes.size <= MAX_STROKES && strokes.sumOf { it.size } <= MAX_POINTS
}

/** Metadata of a stored drawing. Its strokes are a file under the same [id]. */
data class DrawingRef(
    val id: String,
    /** The untouched photo underneath; null for a blank page. */
    val baseImageId: String?,
    /** The flattened picture that is shown; replaced on every edit. */
    val renderImageId: String,
    val aspectRatio: Float,
    val strokeCount: Int,
    val createdAt: Instant,
    val updatedAt: Instant,
)
