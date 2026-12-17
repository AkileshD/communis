package io.github.akileshd.communis.core.crypto

import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * The backup file's encryption, v1 (DECISIONS.md #192): a 42-byte plain header, then the payload
 * in chunks, each AES-256-GCM with the header as AAD and the nonce `noncePrefix ‖ index ‖ last`.
 * The key comes from the user's password through PBKDF2-HMAC-SHA256. Both directions stream;
 * nothing is ever written in plain, and no plaintext is released before its chunk's tag checks.
 */
object BackupCipher {
    val MAGIC: ByteArray = "COMMUNIS".toByteArray(Charsets.US_ASCII)
    const val FORMAT_VERSION = 1
    const val KDF_PBKDF2_SHA256 = 1
    const val HEADER_SIZE = 42
    const val SALT_SIZE = 16
    const val NONCE_PREFIX_SIZE = 7
    const val TAG_BYTES = 16
    const val EXPORT_ITERATIONS = 600_000
    const val EXPORT_CHUNK_SIZE = 1 shl 20
    const val MIN_ITERATIONS = 100_000
    const val MAX_ITERATIONS = 10_000_000
    const val MIN_CHUNK_SIZE = 64 shl 10
    const val MAX_CHUNK_SIZE = 4 shl 20
    private const val KEY_BITS = 256
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    data class Header(val iterations: Int, val salt: ByteArray, val chunkSize: Int, val noncePrefix: ByteArray) {
        fun encode(): ByteArray = ByteBuffer.allocate(HEADER_SIZE)
            .put(MAGIC).putShort(FORMAT_VERSION.toShort()).put(KDF_PBKDF2_SHA256.toByte())
            .putInt(iterations).put(salt).putInt(chunkSize).put(noncePrefix)
            .array()

        override fun equals(other: Any?) = other is Header && iterations == other.iterations && salt.contentEquals(other.salt) &&
            chunkSize == other.chunkSize && noncePrefix.contentEquals(other.noncePrefix)

        override fun hashCode() = iterations * 31 + chunkSize
    }

    /** Why a file can't be opened. Only [NotABackup] and [Unsupported] are told apart before the KDF. */
    sealed class BackupCipherException(message: String) : IOException(message) {
        class NotABackup : BackupCipherException("not a backup")
        class Unsupported : BackupCipherException("unsupported version or parameters")
        /** The first chunk failed: a wrong password and a damaged start look the same (#198 d). */
        class WrongPassword : BackupCipherException("wrong password or damaged")
        class Damaged : BackupCipherException("damaged")
    }

    fun newHeader(
        random: SecureRandom,
        iterations: Int = EXPORT_ITERATIONS,
        chunkSize: Int = EXPORT_CHUNK_SIZE,
    ): Header = Header(
        iterations = iterations,
        salt = ByteArray(SALT_SIZE).also(random::nextBytes),
        chunkSize = chunkSize,
        noncePrefix = ByteArray(NONCE_PREFIX_SIZE).also(random::nextBytes),
    )

    /** Parses and bounds-checks a header before any key work (a hostile header can't make us spin). */
    fun parseHeader(bytes: ByteArray): Header {
        if (bytes.size < HEADER_SIZE || !bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) throw BackupCipherException.NotABackup()
        val buf = ByteBuffer.wrap(bytes, MAGIC.size, HEADER_SIZE - MAGIC.size)
        val version = buf.short.toInt() and 0xFFFF
        val kdf = buf.get().toInt() and 0xFF
        val iterations = buf.int
        val salt = ByteArray(SALT_SIZE).also { buf.get(it) }
        val chunkSize = buf.int
        val prefix = ByteArray(NONCE_PREFIX_SIZE).also { buf.get(it) }
        if (version != FORMAT_VERSION || kdf != KDF_PBKDF2_SHA256) throw BackupCipherException.Unsupported()
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS || chunkSize !in MIN_CHUNK_SIZE..MAX_CHUNK_SIZE) {
            throw BackupCipherException.Unsupported()
        }
        return Header(iterations, salt, chunkSize, prefix)
    }

    /** PBKDF2-HMAC-SHA256 → AES-256. The password array is not cleared here; the caller owns it. */
    fun deriveKey(password: CharArray, header: Header): SecretKeySpec {
        val spec = PBEKeySpec(password, header.salt, header.iterations, KEY_BITS)
        try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            try {
                return SecretKeySpec(raw, "AES")
            } finally {
                raw.fill(0)
            }
        } finally {
            spec.clearPassword()
        }
    }

    /** Writes the header to [out] and returns a stream that encrypts into it; close it to finish. */
    fun encrypt(out: OutputStream, key: SecretKeySpec, header: Header): OutputStream {
        val aad = header.encode()
        out.write(aad)
        return EncryptingStream(out, key, header.chunkSize, header.noncePrefix, aad)
    }

    /**
     * The same chunked AES-256-GCM with a key the caller already has (automatic backups, #235). The
     * caller writes its own plain header first and passes it as [aad]; nothing here writes it.
     */
    fun encryptKeyed(out: OutputStream, key: SecretKeySpec, aad: ByteArray, chunkSize: Int, noncePrefix: ByteArray): OutputStream {
        require(chunkSize in MIN_CHUNK_SIZE..MAX_CHUNK_SIZE && noncePrefix.size == NONCE_PREFIX_SIZE) { "bad parameters" }
        return EncryptingStream(out, key, chunkSize, noncePrefix, aad)
    }

    /** Reads what [encryptKeyed] wrote, after the caller has read and checked the plain header ([aad]). */
    fun decryptKeyed(input: InputStream, key: SecretKeySpec, aad: ByteArray, chunkSize: Int, noncePrefix: ByteArray): InputStream {
        if (chunkSize !in MIN_CHUNK_SIZE..MAX_CHUNK_SIZE || noncePrefix.size != NONCE_PREFIX_SIZE) throw BackupCipherException.Unsupported()
        return DecryptingStream(input, key, chunkSize, noncePrefix, aad)
    }

    /** Bytes [encryptKeyed] writes for [plainBytes] of payload (header not included). */
    fun encryptedSize(plainBytes: Long, chunkSize: Int): Long {
        val chunks = if (plainBytes == 0L) 1L else (plainBytes + chunkSize - 1) / chunkSize
        return plainBytes + chunks * TAG_BYTES
    }

    /**
     * Reads and checks the header from [input] (throws before the KDF on a bad one), derives the key
     * with [password], and returns a stream of the authenticated plaintext.
     */
    fun decrypt(input: InputStream, password: CharArray): InputStream {
        val headerBytes = input.readExactly(HEADER_SIZE) ?: throw BackupCipherException.NotABackup()
        val header = parseHeader(headerBytes)
        val key = deriveKey(password, header)
        return DecryptingStream(input, key, header.chunkSize, header.noncePrefix, headerBytes)
    }

    internal fun nonce(prefix: ByteArray, index: Int, last: Boolean): ByteArray =
        ByteBuffer.allocate(NONCE_PREFIX_SIZE + 5).put(prefix).putInt(index).put(if (last) 1 else 0).array()

    private class EncryptingStream(
        out: OutputStream,
        private val key: SecretKeySpec,
        chunkSize: Int,
        private val noncePrefix: ByteArray,
        private val aad: ByteArray,
    ) : FilterOutputStream(out) {
        private val buffer = ByteArray(chunkSize)
        private var filled = 0
        private var index = 0
        private var closed = false
        private val cipher = Cipher.getInstance(TRANSFORMATION)

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(b: ByteArray, off: Int, len: Int) {
            check(!closed) { "closed" }
            var o = off
            var left = len
            while (left > 0) {
                // A full buffer is only sealed once more data arrives: the last chunk must be flagged.
                if (filled == buffer.size) seal(last = false)
                val n = minOf(left, buffer.size - filled)
                System.arraycopy(b, o, buffer, filled, n)
                filled += n
                o += n
                left -= n
            }
        }

        private fun seal(last: Boolean) {
            if (index == Int.MAX_VALUE) throw IOException("too many chunks")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, nonce(noncePrefix, index, last)))
            cipher.updateAAD(aad)
            out.write(cipher.doFinal(buffer, 0, filled))
            filled = 0
            index++
        }

        override fun flush() = out.flush()

        override fun close() {
            if (closed) return
            closed = true
            try {
                seal(last = true)
                buffer.fill(0)
                out.flush()
            } finally {
                out.close()
            }
        }
    }

    private class DecryptingStream(
        private val input: InputStream,
        private val key: SecretKeySpec,
        chunkSize: Int,
        private val noncePrefix: ByteArray,
        private val aad: ByteArray,
    ) : InputStream() {
        private val record = chunkSize + TAG_BYTES
        private var pending: ByteArray? = input.readUpTo(record)
        private var plain = ByteArray(0)
        private var pos = 0
        private var index = 0
        private var done = false
        private val cipher = Cipher.getInstance(TRANSFORMATION)

        private fun nextChunk(): Boolean {
            if (done) return false
            val current = pending ?: throw BackupCipherException.Damaged()
            // A full record followed by more bytes is a middle chunk; anything else must be the last.
            val next = if (current.size == record) input.readUpTo(record) else ByteArray(0)
            val last = next == null || next.isEmpty()
            if (current.size < TAG_BYTES) throw failure()
            try {
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, nonce(noncePrefix, index, last)))
                cipher.updateAAD(aad)
                plain.fill(0)
                plain = cipher.doFinal(current)
            } catch (e: AEADBadTagException) {
                throw failure()
            } catch (e: GeneralSecurityException) {
                throw failure()
            }
            pos = 0
            index++
            pending = if (last) null else next
            if (last) {
                done = true
                // Bytes after the last chunk: a short record can't have any.
                if (input.read() != -1) throw BackupCipherException.Damaged()
            }
            return true
        }

        private fun failure(): BackupCipherException =
            if (index == 0) BackupCipherException.WrongPassword() else BackupCipherException.Damaged()

        override fun read(): Int {
            while (pos >= plain.size) if (!nextChunk()) return -1
            return plain[pos++].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (pos >= plain.size) if (!nextChunk()) return -1
            val n = minOf(len, plain.size - pos)
            System.arraycopy(plain, pos, b, off, n)
            pos += n
            return n
        }

        override fun available(): Int = plain.size - pos

        override fun close() {
            plain.fill(0)
            input.close()
        }
    }
}

/** Reads exactly [n] bytes, or null if the stream ends first. */
internal fun InputStream.readExactly(n: Int): ByteArray? {
    val out = ByteArray(n)
    var got = 0
    while (got < n) {
        val r = read(out, got, n - got)
        if (r < 0) return null
        got += r
    }
    return out
}

/** Reads up to [n] bytes; null when the stream had already ended, shorter when it ends meanwhile. */
internal fun InputStream.readUpTo(n: Int): ByteArray? {
    val out = ByteArray(n)
    var got = 0
    while (got < n) {
        val r = read(out, got, n - got)
        if (r < 0) break
        got += r
    }
    return if (got == 0) null else if (got == n) out else out.copyOf(got)
}
