package io.github.akileshd.communis.debug.mockup

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip

/**
 * Debug only. Sample pictures for the inline-image mockups, painted in code so no photo (and
 * none of the owner's images) is ever used. The colours here are picture content, not UI colours,
 * so they don't come from the theme.
 */
internal class SampleImage(val bitmap: ImageBitmap) {
    val aspect: Float = bitmap.width.toFloat() / bitmap.height
}

internal object SampleImages {
    private const val LONG = 1200

    /** Landscape 3:2: sea, cliff and a small lighthouse. */
    fun coast(): SampleImage = paint(LONG, LONG * 2 / 3) { c, w, h ->
        sky(c, w, h * 0.62f, 0xFFF3D9B1.toInt(), 0xFF9DB7C9.toInt())
        rect(c, 0f, h * 0.62f, w, h, 0xFF4E6E83.toInt(), 0xFF2F4858.toInt())
        poly(c, 0xFF5B4B3A.toInt(), 0f to h * 0.45f, w * 0.38f to h * 0.52f, w * 0.55f to h, 0f to h)
        tower(c, w * 0.18f, h * 0.30f, w * 0.035f, h * 0.17f)
        sun(c, w * 0.78f, h * 0.30f, h * 0.09f, 0xFFFFF1D6.toInt())
    }

    /** Portrait 3:4: the lighthouse up close. */
    fun lighthouse(): SampleImage = paint(LONG * 3 / 4, LONG) { c, w, h ->
        sky(c, w, h, 0xFFDCE6EC.toInt(), 0xFFF5E3C8.toInt())
        rect(c, 0f, h * 0.82f, w, h, 0xFF7A8C6A.toInt(), 0xFF56664A.toInt())
        tower(c, w * 0.42f, h * 0.22f, w * 0.16f, h * 0.62f)
    }

    /** Square: lavender along a wall. */
    fun lavender(): SampleImage = paint(LONG, LONG) { c, w, h ->
        sky(c, w, h * 0.45f, 0xFFEDE7F0.toInt(), 0xFFD9CCE0.toInt())
        rect(c, 0f, h * 0.45f, w, h * 0.58f, 0xFFB9AFA2.toInt(), 0xFF9C9284.toInt())
        rect(c, 0f, h * 0.58f, w, h, 0xFF6F5B8E.toInt(), 0xFF4A3F63.toInt())
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB59BD6.toInt() }
        var y = h * 0.6f
        var row = 0
        while (y < h) {
            var x = if (row % 2 == 0) 0f else w * 0.03f
            while (x < w) {
                c.drawCircle(x, y, w * 0.012f, dot)
                x += w * 0.06f
            }
            y += h * 0.04f
            row++
        }
    }

    /** Landscape 4:3: the bench facing the hills. */
    fun bench(): SampleImage = paint(LONG, LONG * 3 / 4) { c, w, h ->
        sky(c, w, h * 0.55f, 0xFFE9EEF0.toInt(), 0xFFCFDCD2.toInt())
        poly(c, 0xFF8FA37E.toInt(), 0f to h * 0.55f, w * 0.3f to h * 0.4f, w * 0.65f to h * 0.5f, w to h * 0.38f, w to h, 0f to h)
        rect(c, 0f, h * 0.72f, w, h, 0xFFA9B58F.toInt(), 0xFF7F8C66.toInt())
        val wood = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF6B4E36.toInt() }
        c.drawRect(w * 0.35f, h * 0.70f, w * 0.65f, h * 0.73f, wood)
        c.drawRect(w * 0.35f, h * 0.63f, w * 0.65f, h * 0.655f, wood)
        c.drawRect(w * 0.37f, h * 0.73f, w * 0.385f, h * 0.8f, wood)
        c.drawRect(w * 0.615f, h * 0.73f, w * 0.63f, h * 0.8f, wood)
    }

    /** Portrait 2:3: the cliff path going down. */
    fun path(): SampleImage = paint(LONG * 2 / 3, LONG) { c, w, h ->
        sky(c, w, h * 0.35f, 0xFFF0E2C6.toInt(), 0xFFE2C9A0.toInt())
        rect(c, 0f, h * 0.35f, w, h, 0xFF8C9A6E.toInt(), 0xFF5F6C48.toInt())
        poly(c, 0xFFD8C7A3.toInt(), w * 0.48f to h * 0.35f, w * 0.52f to h * 0.35f, w * 0.75f to h, w * 0.25f to h)
    }

    private fun paint(w: Int, h: Int, draw: (Canvas, Float, Float) -> Unit): SampleImage {
        val bmp = createBitmap(w, h)
        draw(Canvas(bmp), w.toFloat(), h.toFloat())
        return SampleImage(bmp.asImageBitmap())
    }

    private fun sky(c: Canvas, w: Float, bottom: Float, top: Int, low: Int) = rect(c, 0f, 0f, w, bottom, top, low)

    private fun rect(c: Canvas, l: Float, t: Float, r: Float, b: Float, top: Int, bottom: Int) {
        val p = Paint().apply { shader = LinearGradient(0f, t, 0f, b, top, bottom, Shader.TileMode.CLAMP) }
        c.drawRect(l, t, r, b, p)
    }

    private fun poly(c: Canvas, color: Int, vararg points: Pair<Float, Float>) {
        val path = Path()
        points.forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        path.close()
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    private fun sun(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(x, y, r * 2.5f, color, color and 0x00FFFFFF, Shader.TileMode.CLAMP) }
        c.drawCircle(x, y, r * 2.5f, p)
    }

    /** A white tower with two red bands and a dark lamp room. */
    private fun tower(c: Canvas, x: Float, top: Float, width: Float, height: Float) {
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF7F4EE.toInt() }
        val red = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB4493A.toInt() }
        val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2B2B2B.toInt() }
        val lamp = height * 0.12f
        c.drawRect(x + width * 0.15f, top, x + width * 0.85f, top + lamp, dark)
        val body = Path().apply {
            moveTo(x + width * 0.1f, top + lamp)
            lineTo(x + width * 0.9f, top + lamp)
            lineTo(x + width, top + height)
            lineTo(x, top + height)
            close()
        }
        c.drawPath(body, white)
        c.withClip(body) {
            drawRect(x, top + height * 0.38f, x + width, top + height * 0.5f, red)
            drawRect(x, top + height * 0.7f, x + width, top + height * 0.82f, red)
        }
    }
}
