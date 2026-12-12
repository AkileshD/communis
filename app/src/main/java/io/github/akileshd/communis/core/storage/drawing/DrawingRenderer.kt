package io.github.akileshd.communis.core.storage.drawing

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import io.github.akileshd.communis.core.common.IoDispatcher
import io.github.akileshd.communis.core.designsystem.DrawingColors
import io.github.akileshd.communis.core.storage.ImageScaling
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.domain.drawing.PageMath
import io.github.akileshd.communis.domain.drawing.Smoothing
import io.github.akileshd.communis.domain.model.DrawingContent
import io.github.akileshd.communis.domain.model.Stroke
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Flattens a drawing into a picture for the image pipeline (DECISIONS.md #142). */
interface DrawingRenderer {
    /**
     * Draws [content] over [baseImageId] (or its blank page, [aspect] = width / height) into a new
     * import file, ≤ 2560 px on the long edge. The caller imports it, which deletes it. Throws `IOException`.
     */
    suspend fun render(content: DrawingContent, aspect: Float, baseImageId: String?): File
}

class AppDrawingRenderer @Inject constructor(
    private val images: ImageStore,
    @IoDispatcher private val io: CoroutineDispatcher,
) : DrawingRenderer {
    override suspend fun render(content: DrawingContent, aspect: Float, baseImageId: String?): File = withContext(io) {
        val bitmap = if (baseImageId != null) base(baseImageId) else blank(content, aspect)
        val out = images.newImportFile()
        try {
            val canvas = Canvas(bitmap)
            val paint = strokePaint()
            content.strokes.forEach { s ->
                paint.color = DrawingColors.on(s.color, content.page).toArgb()
                paint.strokeWidth = PageMath.toPixels(s.width, bitmap.width.toFloat())
                canvas.drawPath(s.toPath(bitmap.width.toFloat(), bitmap.height.toFloat()), paint)
            }
            // Lossless here; the image pipeline does the one JPEG encode.
            FileOutputStream(out).use { if (!bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it)) throw IOException("encode failed") }
            out
        } catch (e: IOException) {
            out.delete()
            throw e
        } finally {
            bitmap.recycle()
        }
    }

    /** Stored images are already upright and within the size limit. */
    private fun base(id: String): Bitmap {
        val opts = BitmapFactory.Options().apply {
            inMutable = true
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(images.fileFor(id).path, opts) ?: throw IOException("base image unreadable")
    }

    private fun blank(content: DrawingContent, aspect: Float): Bitmap {
        val edge = ImageScaling.MAX_EDGE
        val w = if (aspect >= 1f) edge else (edge * aspect).roundToInt().coerceAtLeast(1)
        val h = if (aspect >= 1f) (edge / aspect).roundToInt().coerceAtLeast(1) else edge
        return createBitmap(w, h).also { it.eraseColor(DrawingColors.background(content.page).toArgb()) }
    }

    private companion object {
        const val PNG_QUALITY = 100
    }
}

/** Round caps and joins, for the screen and the render alike. */
internal fun strokePaint(): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
}

/** The smoothed stroke on a page of [w] × [h] px (#143). The screen and the render share it. */
internal fun Stroke.toPath(w: Float, h: Float): Path = Path().apply {
    moveTo(PageMath.toPixels(points[0], w), PageMath.toPixels(points[1], h))
    val quads = Smoothing.quads(points)
    if (quads.isEmpty()) {
        // A dot: a hair of a line, so the round cap is painted.
        rLineTo(DOT_LINE, 0f)
        return@apply
    }
    for (i in quads.indices step 4) {
        quadTo(
            PageMath.toPixels(quads[i], w), PageMath.toPixels(quads[i + 1], h),
            PageMath.toPixels(quads[i + 2], w), PageMath.toPixels(quads[i + 3], h),
        )
    }
}

private const val DOT_LINE = 0.01f
