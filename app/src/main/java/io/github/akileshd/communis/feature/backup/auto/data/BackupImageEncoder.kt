package io.github.akileshd.communis.feature.backup.auto.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.scale
import io.github.akileshd.communis.core.storage.ImageScaling
import io.github.akileshd.communis.feature.backup.auto.domain.BackupDownscale
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject

/** Makes the copy of a stored photo that goes into a blob (#238). Only the app's own stored JPEGs come here. */
interface BackupImageEncoder {
    /** Width and height of a stored JPEG, or null if it can't be read. */
    fun bounds(file: File): Pair<Int, Int>?

    /** Writes [file] scaled to a long edge of [longEdge] (never up) as a JPEG at [quality] into [out]. */
    fun encode(file: File, out: File, longEdge: Int, quality: Int)
}

class BitmapBackupImageEncoder @Inject constructor() : BackupImageEncoder {
    override fun bounds(file: File): Pair<Int, Int>? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        return if (o.outWidth > 0 && o.outHeight > 0) o.outWidth to o.outHeight else null
    }

    override fun encode(file: File, out: File, longEdge: Int, quality: Int) {
        val (w, h) = bounds(file) ?: throw IOException("undecodable image")
        // Stored images are at most 2560 px (#64), so this decode is bounded.
        val opts = BitmapFactory.Options().apply {
            inSampleSize = ImageScaling.sampleSize(w, h, longEdge)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val sampled = BitmapFactory.decodeFile(file.path, opts) ?: throw IOException("undecodable image")
        val target = ImageScaling.fit(sampled.width, sampled.height, longEdge)
        val scaled = if (target.width != sampled.width || target.height != sampled.height) {
            sampled.scale(target.width, target.height).also { if (it !== sampled) sampled.recycle() }
        } else {
            sampled
        }
        try {
            FileOutputStream(out).use { o -> if (!scaled.compress(Bitmap.CompressFormat.JPEG, quality, o)) throw IOException("encode failed") }
        } finally {
            scaled.recycle()
        }
    }
}

/** Runs [BackupDownscale]'s steps: the file to store and whether it is a new temp file the caller deletes. */
internal fun BackupImageEncoder.storedCopy(file: File, scratch: File): Pair<File, Boolean> {
    val (w, h) = bounds(file) ?: throw IOException("undecodable image")
    var step = BackupDownscale.first(w, h, file.length())
    if (step is BackupDownscale.Step.AsIs) return file to false
    while (true) {
        val e = step as BackupDownscale.Step.Encode
        encode(file, scratch, e.longEdge, e.quality)
        step = BackupDownscale.next(e, scratch.length()) ?: return scratch to true
    }
}
