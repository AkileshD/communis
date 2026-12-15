package io.github.akileshd.communis.core.storage

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Metadata segments in a backup's JPEGs (DECISIONS.md #198 c). */
class JpegSegmentsTest {
    private fun seg(marker: Int, payload: Int) = byteArrayOf(0xFF.toByte(), marker.toByte(), ((payload + 2) shr 8).toByte(), (payload + 2).toByte()) + ByteArray(payload)
    private val soi = byteArrayOf(0xFF.toByte(), 0xD8.toByte())
    private val sos = byteArrayOf(0xFF.toByte(), 0xDA.toByte(), 0, 2)

    private fun scan(vararg parts: ByteArray) = JpegSegments.hasMetadata(ByteArrayInputStream(parts.fold(ByteArray(0)) { a, b -> a + b }))

    @Test fun jfifAndTablesAreClean() = assertEquals(false, scan(soi, seg(0xE0, 14), seg(0xDB, 65), seg(0xC0, 15), seg(0xC4, 30), sos))

    @Test fun exifXmpAndCommentsAreMetadata() {
        for (m in listOf(0xE1, 0xE2, 0xED, 0xEF, 0xFE)) assertEquals("marker $m", true, scan(soi, seg(0xE0, 14), seg(m, 40), sos))
    }

    private fun icc(payload: Int, id: String = "ICC_PROFILE\u0000"): ByteArray {
        val idBytes = id.toByteArray(Charsets.US_ASCII)
        val body = idBytes + ByteArray(payload - idBytes.size)
        return byteArrayOf(0xFF.toByte(), 0xE2.toByte(), ((payload + 2) shr 8).toByte(), (payload + 2).toByte()) + body
    }

    /** What Android's own encoder writes: JFIF, an sRGB ICC profile, tables. */
    @Test fun anIccColourProfileIsNotMetadata() = assertEquals(false, scan(soi, seg(0xE0, 14), icc(470), seg(0xDB, 65), sos))

    @Test fun otherApp2SegmentsAreMetadata() {
        assertEquals(true, scan(soi, icc(470, "MPF\u0000xxxxxxxx"), sos))
        assertEquals(true, scan(soi, icc(470), seg(0xE1, 30), sos))
        assertEquals(true, scan(soi, seg(0xE2, 4), sos))
    }

    @Test fun fillBytesAreSkipped() = assertEquals(true, scan(soi, byteArrayOf(0xFF.toByte()), seg(0xE1, 4), sos))

    @Test fun brokenHeadersAreNull() {
        assertNull(scan(byteArrayOf(0x89.toByte(), 0x50)))
        assertNull(scan(soi, seg(0xE0, 14)))
        assertNull(scan(soi, byteArrayOf(0xFF.toByte(), 0xE1.toByte(), 0, 1), sos))
        assertNull(scan(soi, byteArrayOf(0xFF.toByte(), 0xE1.toByte(), 0x10, 0), sos))
        assertNull(scan(soi, byteArrayOf(0xFF.toByte(), 0xD9.toByte())))
    }
}
