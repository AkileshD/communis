package io.github.akileshd.communis.core.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeystoreKeyWrapperTest {
    private val wrapper = KeystoreKeyWrapper("communis_test_kek")

    @After fun tearDown() = wrapper.deleteKey()

    @Test fun roundTrips() {
        val secret = ByteArray(32) { it.toByte() }
        val wrapped = wrapper.wrap(secret)
        assertEquals(WrappedKeyCodec.IV_BYTES, wrapped.iv.size)
        assertEquals(48, wrapped.ciphertext.size)
        assertArrayEquals(secret, wrapper.unwrap(wrapped))
    }

    @Test fun freshIvEveryTime() {
        val secret = ByteArray(32) { 5 }
        val a = wrapper.wrap(secret)
        val b = wrapper.wrap(secret)
        assertFalse(a.iv.contentEquals(b.iv))
        assertFalse(a.ciphertext.contentEquals(b.ciphertext))
    }

    @Test fun tamperingIsDetected() {
        val wrapped = wrapper.wrap(ByteArray(32) { 9 })
        wrapped.ciphertext[0] = (wrapped.ciphertext[0].toInt() xor 1).toByte()
        val error = runCatching { wrapper.unwrap(wrapped) }.exceptionOrNull()
        assertTrue("got $error", error is KeyWrapException.CipherFailure)
    }

    @Test fun missingKeyIsReported() {
        val wrapped = wrapper.wrap(ByteArray(32))
        wrapper.deleteKey()
        val error = runCatching { wrapper.unwrap(wrapped) }.exceptionOrNull()
        assertTrue("got $error", error is KeyWrapException.KeyMissing)
    }
}
