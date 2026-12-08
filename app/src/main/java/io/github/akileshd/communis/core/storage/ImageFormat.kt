package io.github.akileshd.communis.core.storage

/** Image formats accepted on import, detected from magic bytes (never from the name or MIME type). */
enum class ImageFormat {
    JPEG, PNG, GIF, WEBP, HEIF;

    companion object {
        /** Bytes needed by [detect]. */
        const val HEADER_BYTES = 16

        private val HEIF_BRANDS = setOf("heic", "heix", "hevc", "hevx", "heim", "heis", "mif1", "msf1", "avif", "avis")

        fun detect(header: ByteArray): ImageFormat? {
            fun at(i: Int) = if (i < header.size) header[i].toInt() and 0xFF else -1
            fun ascii(from: Int, len: Int): String? =
                if (from + len <= header.size) String(header, from, len, Charsets.US_ASCII) else null
            return when {
                at(0) == 0xFF && at(1) == 0xD8 && at(2) == 0xFF -> JPEG
                at(0) == 0x89 && ascii(1, 3) == "PNG" && at(4) == 0x0D && at(5) == 0x0A -> PNG
                ascii(0, 4) == "GIF8" -> GIF
                ascii(0, 4) == "RIFF" && ascii(8, 4) == "WEBP" -> WEBP
                ascii(4, 4) == "ftyp" && ascii(8, 4) in HEIF_BRANDS -> HEIF
                else -> null
            }
        }
    }
}
