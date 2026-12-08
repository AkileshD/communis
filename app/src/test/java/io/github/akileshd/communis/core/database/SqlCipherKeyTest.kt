package io.github.akileshd.communis.core.database

import org.junit.Assert.assertEquals
import org.junit.Test

class SqlCipherKeyTest {
    @Test fun formatsRawKey() {
        val key = ByteArray(32) { it.toByte() }
        key[31] = 0xFF.toByte()
        val pass = String(SqlCipherKey.rawKeyPassphrase(key), Charsets.US_ASCII)
        assertEquals("x'000102030405060708090A0B0C0D0E0F101112131415161718191A1B1C1D1EFF'", pass)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsWrongLength() {
        SqlCipherKey.rawKeyPassphrase(ByteArray(16))
    }
}
