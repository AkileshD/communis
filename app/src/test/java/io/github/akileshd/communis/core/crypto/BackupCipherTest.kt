package io.github.akileshd.communis.core.crypto

import io.github.akileshd.communis.core.crypto.BackupCipher.BackupCipherException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

/** The chunked AES-GCM backup format, v1 (DECISIONS.md #192). */
class BackupCipherTest {
    private val random = SecureRandom()
    private val password = "correct horse battery".toCharArray()
    private val chunk = BackupCipher.MIN_CHUNK_SIZE

    private fun header() = BackupCipher.newHeader(random, iterations = BackupCipher.MIN_ITERATIONS, chunkSize = chunk)

    private fun seal(plain: ByteArray, h: BackupCipher.Header = header(), pw: CharArray = password): ByteArray {
        val out = ByteArrayOutputStream()
        BackupCipher.encrypt(out, BackupCipher.deriveKey(pw, h), h).use { it.write(plain) }
        return out.toByteArray()
    }

    private fun open(file: ByteArray, pw: CharArray = password): ByteArray =
        BackupCipher.decrypt(ByteArrayInputStream(file), pw).use { it.readBytes() }

    private fun bytes(n: Int) = ByteArray(n).also(random::nextBytes)

    @Test fun roundTripsEverySizeAroundAChunk() {
        for (n in listOf(0, 1, chunk - 1, chunk, chunk + 1, 3 * chunk, 3 * chunk + 17)) {
            val plain = bytes(n)
            assertArrayEquals("size $n", plain, open(seal(plain)))
        }
    }

    @Test fun theHeaderIs42BytesAndPlain() {
        val h = header()
        val file = seal(bytes(10), h)
        assertEquals(42, BackupCipher.HEADER_SIZE)
        assertArrayEquals(h.encode(), file.copyOfRange(0, 42))
        assertEquals("COMMUNIS", String(file, 0, 8, Charsets.US_ASCII))
        assertEquals(h, BackupCipher.parseHeader(file.copyOfRange(0, 42)))
    }

    @Test fun nothingOfThePlaintextShowsInTheFile() {
        val plain = "the first word was a circle".repeat(500).toByteArray()
        val file = seal(plain)
        assertFalse(String(file, Charsets.ISO_8859_1).contains("first word"))
    }

    @Test fun aWrongPasswordFailsTheFirstChunk() {
        val file = seal(bytes(1000))
        assertThrows(BackupCipherException.WrongPassword::class.java) { open(file, "wrong horse battery".toCharArray()) }
    }

    @Test fun aTruncatedFileFails() {
        val file = seal(bytes(3 * chunk + 100))
        // Cut inside the last chunk, at a chunk boundary (the last chunk is gone), and inside the header.
        assertThrows(BackupCipherException.Damaged::class.java) { open(file.copyOf(file.size - 10)) }
        val record = chunk + BackupCipher.TAG_BYTES
        assertThrows(BackupCipherException.Damaged::class.java) { open(file.copyOf(BackupCipher.HEADER_SIZE + 3 * record)) }
        assertThrows(BackupCipherException.NotABackup::class.java) { open(file.copyOf(20)) }
    }

    @Test fun bytesAfterTheLastChunkFail() {
        val exact = seal(bytes(2 * chunk))
        assertThrows(BackupCipherException.Damaged::class.java) { open(exact + byteArrayOf(0)) }
        val short = seal(bytes(100))
        // Here the short last chunk now looks like the start of a full one: it fails at once.
        assertThrows(BackupCipherException::class.java) { open(short + bytes(chunk + 40)) }
    }

    @Test fun reorderedChunksFail() {
        val file = seal(bytes(3 * chunk + 5))
        val record = chunk + BackupCipher.TAG_BYTES
        val h = BackupCipher.HEADER_SIZE
        val swapped = file.copyOf()
        System.arraycopy(file, h + record, swapped, h, record)
        System.arraycopy(file, h, swapped, h + record, record)
        assertThrows(BackupCipherException::class.java) { open(swapped) }
    }

    @Test fun aFlippedBitAnywhereFails() {
        val file = seal(bytes(2 * chunk + 9))
        for (i in listOf(BackupCipher.HEADER_SIZE + 3, BackupCipher.HEADER_SIZE + chunk + 40, file.size - 1)) {
            val bad = file.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertThrows("byte $i", BackupCipherException::class.java) { open(bad) }
        }
    }

    @Test fun anEditedHeaderFailsBecauseItIsAuthenticated() {
        val file = seal(bytes(500))
        // The last byte of the nonce prefix is not checked by bounds, only by the tags.
        val bad = file.copyOf().also { it[41] = (it[41].toInt() xor 1).toByte() }
        assertThrows(BackupCipherException::class.java) { open(bad) }
    }

    @Test fun hostileHeadersAreRefusedBeforeTheKdf() {
        val good = header().encode()
        fun withInt(at: Int, value: Int) = good.copyOf().also { java.nio.ByteBuffer.wrap(it).putInt(at, value) }
        assertThrows(BackupCipherException.Unsupported::class.java) { BackupCipher.parseHeader(withInt(11, 99_999)) }
        assertThrows(BackupCipherException.Unsupported::class.java) { BackupCipher.parseHeader(withInt(11, 10_000_001)) }
        assertThrows(BackupCipherException.Unsupported::class.java) { BackupCipher.parseHeader(withInt(31, chunk - 1)) }
        assertThrows(BackupCipherException.Unsupported::class.java) { BackupCipher.parseHeader(withInt(31, (4 shl 20) + 1)) }
        val v2 = good.copyOf().also { it[9] = 2 }
        assertThrows(BackupCipherException.Unsupported::class.java) { BackupCipher.parseHeader(v2) }
        val kdf = good.copyOf().also { it[10] = 2 }
        assertThrows(BackupCipherException.Unsupported::class.java) { BackupCipher.parseHeader(kdf) }
        val notOurs = good.copyOf().also { it[0] = 'X'.code.toByte() }
        assertThrows(BackupCipherException.NotABackup::class.java) { BackupCipher.parseHeader(notOurs) }
    }

    @Test fun exportUsesTheDecidedParameters() {
        val h = BackupCipher.newHeader(random)
        assertEquals(600_000, h.iterations)
        assertEquals(1 shl 20, h.chunkSize)
        assertEquals(16, h.salt.size)
        assertEquals(7, h.noncePrefix.size)
    }

    @Test fun theNonceCarriesIndexAndLastFlag() {
        val prefix = ByteArray(7) { it.toByte() }
        val n = BackupCipher.nonce(prefix, 258, last = true)
        assertEquals(12, n.size)
        assertArrayEquals(byteArrayOf(0, 0, 1, 2, 1), n.copyOfRange(7, 12))
        assertEquals(0, BackupCipher.nonce(prefix, 0, last = false)[11].toInt())
    }
}
