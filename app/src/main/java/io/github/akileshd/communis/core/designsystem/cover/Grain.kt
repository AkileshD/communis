package io.github.akileshd.communis.core.designsystem.cover

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import java.util.Random

/** A small tiling film-grain texture, generated once from a fixed seed (same grain every run). */
internal object Grain {
    private const val SIZE = 128
    private const val SEED = 0x636F6D6DL
    private const val MAX_ALPHA = 34

    /** Draw strength: cards and the entry hero vs thumbnails and chip covers. */
    const val STRENGTH_LARGE = 0.6f
    const val STRENGTH_SMALL = 0.35f

    private val bitmap: ImageBitmap by lazy {
        val rnd = Random(SEED)
        val pixels = IntArray(SIZE * SIZE) {
            val light = rnd.nextBoolean()
            val alpha = rnd.nextInt(MAX_ALPHA)
            val v = if (light) 0xFF else 0x00
            (alpha shl 24) or (v shl 16) or (v shl 8) or v
        }
        Bitmap.createBitmap(pixels, SIZE, SIZE, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    val brush: ShaderBrush by lazy { ShaderBrush(ImageShader(bitmap, TileMode.Repeated, TileMode.Repeated)) }
}
