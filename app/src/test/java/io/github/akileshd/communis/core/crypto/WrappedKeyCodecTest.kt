package io.github.akileshd.communis.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WrappedKeyCodecTest {
    private val sample = WrappedKey(ByteArray(12) { 1 }, ByteArray(48) { 2 })

    @Test fun roundTrips() {
        val encoded = WrappedKeyCodec.encode(sample)
        assertEquals(WrappedKeyCodec.ENCODED_BYTES, encoded.size)
        val decoded = WrappedKeyCodec.decode(encoded)
        assertArrayEquals(sample.iv, decoded?.iv)
        assertArrayEquals(sample.ciphertext, decoded?.ciphertext)
    }

    @Test fun rejectsWrongSize() {
        val encoded = WrappedKeyCodec.encode(sample)
        assertNull(WrappedKeyCodec.decode(encoded.copyOf(encoded.size - 1)))
        assertNull(WrappedKeyCodec.decode(encoded + 0))
        assertNull(WrappedKeyCodec.decode(ByteArray(0)))
    }

    @Test fun rejectsBadMagic() {
        val encoded = WrappedKeyCodec.encode(sample).also { it[0] = 'X'.code.toByte() }
        assertNull(WrappedKeyCodec.decode(encoded))
    }

    @Test fun rejectsUnknownVersion() {
        val encoded = WrappedKeyCodec.encode(sample).also { it[3] = 2 }
        assertNull(WrappedKeyCodec.decode(encoded))
    }

    @Test fun rejectsWrongIvLength() {
        val encoded = WrappedKeyCodec.encode(sample).also { it[4] = 16 }
        assertNull(WrappedKeyCodec.decode(encoded))
    }

    @Test(expected = IllegalArgumentException::class)
    fun encodeRejectsBadIv() {
        WrappedKeyCodec.encode(WrappedKey(ByteArray(16), ByteArray(48)))
    }
}
