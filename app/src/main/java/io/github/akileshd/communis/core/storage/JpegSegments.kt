package io.github.akileshd.communis.core.storage

import java.io.InputStream

/**
 * Walks a JPEG's segments up to the start of scan (DECISIONS.md #198 c). Says whether it carries
 * metadata (APP1–APP15: EXIF, XMP…; COM) that a backup image must not bring in. The one exception
 * is an APP2 colour profile (`ICC_PROFILE`): Android's own encoder writes one into every image the
 * app stores, and it says nothing about the person. Null when the header isn't well formed.
 */
object JpegSegments {
    private const val MARK = 0xFF
    private const val SOI = 0xD8
    private const val EOI = 0xD9
    private const val SOS = 0xDA
    private const val TEM = 0x01
    private val RST = 0xD0..0xD7
    private val APP_METADATA = 0xE1..0xEF
    private const val COM = 0xFE
    private const val APP2 = 0xE2
    private val ICC_ID = "ICC_PROFILE\u0000".toByteArray(Charsets.US_ASCII)

    fun hasMetadata(input: InputStream): Boolean? {
        if (input.read() != MARK || input.read() != SOI) return null
        var metadata = false
        while (true) {
            var b = input.read()
            if (b != MARK) return null
            // Fill bytes: any number of 0xFF before the marker.
            while (b == MARK) b = input.read()
            when (b) {
                -1, EOI -> return null
                SOS -> return metadata
                TEM, in RST -> continue
            }
            val hi = input.read()
            val lo = input.read()
            if (hi < 0 || lo < 0) return null
            val length = (hi shl 8) or lo
            if (length < 2) return null
            var left = length - 2L
            if (b == APP2 && left >= ICC_ID.size) {
                val id = ByteArray(ICC_ID.size)
                if (!input.readFully(id)) return null
                left -= id.size
                if (!id.contentEquals(ICC_ID)) metadata = true
            } else if (b in APP_METADATA || b == COM) {
                metadata = true
            }
            if (!input.skipFully(left)) return null
        }
    }

    private fun InputStream.readFully(into: ByteArray): Boolean {
        var off = 0
        while (off < into.size) {
            val n = read(into, off, into.size - off)
            if (n < 0) return false
            off += n
        }
        return true
    }

    private fun InputStream.skipFully(n: Long): Boolean {
        var left = n
        while (left > 0) {
            val skipped = skip(left)
            if (skipped > 0) {
                left -= skipped
            } else {
                if (read() < 0) return false
                left--
            }
        }
        return true
    }
}
