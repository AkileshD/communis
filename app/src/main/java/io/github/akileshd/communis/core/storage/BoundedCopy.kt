package io.github.akileshd.communis.core.storage

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

/** Thrown when an input is over a byte or pixel limit. */
class ImageTooLargeException : IOException("image over limit")

/**
 * The one bounded copy used for every incoming image (Photo Picker, clipboard, share sheet):
 * reads at most [maxBytes] from [input] into [target], syncing it to disk. [acceptHeader] sees the
 * first bytes once and can stop the copy early (magic-byte check); then null is returned.
 */
object BoundedCopy {
    private const val BUFFER = 64 * 1024

    /** Returns the header bytes (up to [headerBytes]), or null if [acceptHeader] refused them. */
    @Throws(IOException::class)
    fun copy(
        input: InputStream,
        target: File,
        maxBytes: Long,
        headerBytes: Int = ImageFormat.HEADER_BYTES,
        acceptHeader: (ByteArray) -> Boolean = { true },
    ): ByteArray? {
        FileOutputStream(target).use { out ->
            val buf = ByteArray(BUFFER)
            var total = 0L
            var header: ByteArray? = null
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (header == null) {
                    header = buf.copyOf(minOf(n, headerBytes))
                    if (header.size >= headerBytes && !acceptHeader(header)) return null
                }
                total += n
                if (total > maxBytes) throw ImageTooLargeException()
                out.write(buf, 0, n)
            }
            out.fd.sync()
            return header ?: ByteArray(0)
        }
    }
}
