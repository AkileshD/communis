package io.github.akileshd.communis.feature.backup.auto.domain

import io.github.akileshd.communis.core.crypto.BackupCipher
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Why a file in the backup folder can't be used. Never shown as is: each maps to one plain line. */
sealed class AutoFormatException(message: String) : IOException(message) {
    class NotOurs : AutoFormatException("not an automatic backup file")
    class Unsupported : AutoFormatException("unsupported version")
    class WrongPassword : AutoFormatException("wrong password")
    class Damaged(why: String) : AutoFormatException(why)
}

/**
 * The folder's key ring (DECISIONS.md #236): the data key wrapped by a key from the password.
 *
 * ```
 * "CMKR" | version u8 = 1 | kdf u8 = 1 (PBKDF2-HMAC-SHA256) | iterations u32 | salt 16 | keyId 16 | IV 12 | ciphertext + tag 48
 * ```
 * AES-256-GCM, everything before the IV is the AAD, so no field can be changed unnoticed.
 */
object AutoKeyring {
    private val MAGIC = "CMKR".toByteArray(Charsets.US_ASCII)
    private const val VERSION = 1
    private const val KDF_PBKDF2 = 1
    const val KEY_BYTES = 32
    const val KEY_ID_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BYTES = 16
    private const val AAD_BYTES = 4 + 1 + 1 + 4 + BackupCipher.SALT_SIZE + KEY_ID_BYTES
    const val SIZE = AAD_BYTES + IV_BYTES + KEY_BYTES + TAG_BYTES

    data class Parsed(val iterations: Int, val salt: ByteArray, val keyId: ByteArray, val iv: ByteArray, val sealed: ByteArray, val aad: ByteArray) {
        override fun equals(other: Any?) = other is Parsed && aad.contentEquals(other.aad) && iv.contentEquals(other.iv) && sealed.contentEquals(other.sealed)
        override fun hashCode() = aad.contentHashCode()
    }

    /** Wraps [dataKey] under [password]. The caller clears both afterwards. */
    fun create(
        dataKey: ByteArray,
        keyId: ByteArray,
        password: CharArray,
        random: SecureRandom,
        iterations: Int = BackupCipher.EXPORT_ITERATIONS,
    ): ByteArray {
        require(dataKey.size == KEY_BYTES && keyId.size == KEY_ID_BYTES)
        val salt = ByteArray(BackupCipher.SALT_SIZE).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val aad = ByteBuffer.allocate(AAD_BYTES).put(MAGIC).put(VERSION.toByte()).put(KDF_PBKDF2.toByte())
            .putInt(iterations).put(salt).put(keyId).array()
        val kek = passwordKey(password, salt, iterations)
        val cipher = Cipher.getInstance(GCM)
        cipher.init(Cipher.ENCRYPT_MODE, kek, GCMParameterSpec(TAG_BYTES * 8, iv))
        cipher.updateAAD(aad)
        return aad + iv + cipher.doFinal(dataKey)
    }

    /** Checks the layout and bounds before any key work, so a hostile file can't make us spin. */
    fun parse(bytes: ByteArray): Parsed {
        if (bytes.size < MAGIC.size || !bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) throw AutoFormatException.NotOurs()
        if (bytes.size != SIZE) throw AutoFormatException.Damaged("keyring size")
        val buf = ByteBuffer.wrap(bytes, MAGIC.size, SIZE - MAGIC.size)
        val version = buf.get().toInt() and 0xFF
        val kdf = buf.get().toInt() and 0xFF
        if (version != VERSION || kdf != KDF_PBKDF2) throw AutoFormatException.Unsupported()
        val iterations = buf.int
        if (iterations !in BackupCipher.MIN_ITERATIONS..BackupCipher.MAX_ITERATIONS) throw AutoFormatException.Unsupported()
        val salt = ByteArray(BackupCipher.SALT_SIZE).also { buf.get(it) }
        val keyId = ByteArray(KEY_ID_BYTES).also { buf.get(it) }
        val iv = ByteArray(IV_BYTES).also { buf.get(it) }
        val sealed = ByteArray(KEY_BYTES + TAG_BYTES).also { buf.get(it) }
        return Parsed(iterations, salt, keyId, iv, sealed, bytes.copyOfRange(0, AAD_BYTES))
    }

    /** The data key, or [AutoFormatException.WrongPassword] (a wrong password and a changed ring look the same). */
    fun open(parsed: Parsed, password: CharArray): ByteArray {
        val kek = passwordKey(password, parsed.salt, parsed.iterations)
        return try {
            val cipher = Cipher.getInstance(GCM)
            cipher.init(Cipher.DECRYPT_MODE, kek, GCMParameterSpec(TAG_BYTES * 8, parsed.iv))
            cipher.updateAAD(parsed.aad)
            cipher.doFinal(parsed.sealed).also { if (it.size != KEY_BYTES) throw AutoFormatException.Damaged("key size") }
        } catch (e: AEADBadTagException) {
            throw AutoFormatException.WrongPassword()
        } catch (e: GeneralSecurityException) {
            throw AutoFormatException.WrongPassword()
        }
    }

    private fun passwordKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec =
        BackupCipher.deriveKey(password, BackupCipher.Header(iterations, salt, BackupCipher.EXPORT_CHUNK_SIZE, ByteArray(BackupCipher.NONCE_PREFIX_SIZE)))

    private const val GCM = "AES/GCM/NoPadding"
}

/** HKDF-SHA256 (RFC 5869) with the platform's HMAC; no salt (a zero-filled one, as the RFC says). */
object Hkdf {
    private const val HASH = 32

    fun derive(ikm: ByteArray, info: String, length: Int = HASH): ByteArray {
        require(length in 1..255 * HASH)
        val prk = hmac(ByteArray(HASH), ikm)
        val out = java.io.ByteArrayOutputStream(length)
        var t = ByteArray(0)
        var counter = 1
        while (out.size() < length) {
            t = hmac(prk, t + info.toByteArray(Charsets.UTF_8) + byteArrayOf(counter.toByte()))
            out.write(t)
            counter++
        }
        prk.fill(0)
        return out.toByteArray().copyOf(length)
    }

    fun hmac(key: ByteArray, data: ByteArray): ByteArray = Mac.getInstance(HMAC).run {
        init(SecretKeySpec(key, HMAC))
        doFinal(data)
    }

    const val HMAC = "HmacSHA256"
}

/** The two keys every snapshot and blob use, both from the one data key (#236). */
class AutoKeys(dataKey: ByteArray, val keyId: ByteArray) {
    val snapshotKey: SecretKeySpec = Hkdf.derive(dataKey, INFO_ENC).let { raw -> SecretKeySpec(raw, "AES").also { raw.fill(0) } }
    private val nameKey: ByteArray = Hkdf.derive(dataKey, INFO_NAME)

    /** A blob's name: HMAC-SHA256 of the original file's bytes, lower-case hex (#235). */
    fun blobName(input: InputStream): String {
        val mac = Mac.getInstance(Hkdf.HMAC).apply { init(SecretKeySpec(nameKey, Hkdf.HMAC)) }
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            mac.update(buf, 0, n)
        }
        return mac.doFinal().toHex()
    }

    fun wipe() = nameKey.fill(0)

    companion object {
        const val INFO_ENC = "communis auto-backup enc v1"
        const val INFO_NAME = "communis auto-backup name v1"
    }
}

/** Snapshot and blob headers (#235). Each is plain and is every chunk's AAD. */
object AutoHeaders {
    private val SNAP = "COMMSNAP".toByteArray(Charsets.US_ASCII)
    private val BLOB = "COMMBLOB".toByteArray(Charsets.US_ASCII)
    private const val VERSION = 1
    const val BLOB_HEADER_SIZE = 8 + 2 + 4 + BackupCipher.NONCE_PREFIX_SIZE
    const val SNAPSHOT_HEADER_SIZE = 8 + 2 + 2 + AutoKeyring.SIZE + 4 + BackupCipher.NONCE_PREFIX_SIZE
    const val CHUNK_SIZE = BackupCipher.EXPORT_CHUNK_SIZE

    data class Params(val chunkSize: Int, val noncePrefix: ByteArray)

    fun newPrefix(random: SecureRandom) = ByteArray(BackupCipher.NONCE_PREFIX_SIZE).also(random::nextBytes)

    fun snapshot(keyring: ByteArray, prefix: ByteArray, chunkSize: Int = CHUNK_SIZE): ByteArray {
        require(keyring.size == AutoKeyring.SIZE && prefix.size == BackupCipher.NONCE_PREFIX_SIZE)
        return ByteBuffer.allocate(SNAPSHOT_HEADER_SIZE).put(SNAP).putShort(VERSION.toShort()).putShort(keyring.size.toShort())
            .put(keyring).putInt(chunkSize).put(prefix).array()
    }

    fun blob(prefix: ByteArray, chunkSize: Int = CHUNK_SIZE): ByteArray =
        ByteBuffer.allocate(BLOB_HEADER_SIZE).put(BLOB).putShort(VERSION.toShort()).putInt(chunkSize).put(prefix).array()

    /** Reads a snapshot header: the whole header bytes (the AAD), the key ring inside it, and the stream parameters. */
    fun readSnapshot(input: InputStream): Triple<ByteArray, ByteArray, Params> {
        val start = input.readFully(8 + 2 + 2) ?: throw AutoFormatException.NotOurs()
        if (!start.copyOfRange(0, 8).contentEquals(SNAP)) throw AutoFormatException.NotOurs()
        val b = ByteBuffer.wrap(start, 8, 4)
        if ((b.short.toInt() and 0xFFFF) != VERSION) throw AutoFormatException.Unsupported()
        if ((b.short.toInt() and 0xFFFF) != AutoKeyring.SIZE) throw AutoFormatException.Damaged("keyring length")
        val rest = input.readFully(AutoKeyring.SIZE + 4 + BackupCipher.NONCE_PREFIX_SIZE) ?: throw AutoFormatException.Damaged("short header")
        val keyring = rest.copyOfRange(0, AutoKeyring.SIZE)
        val p = ByteBuffer.wrap(rest, AutoKeyring.SIZE, 4 + BackupCipher.NONCE_PREFIX_SIZE)
        val params = Params(p.int, ByteArray(BackupCipher.NONCE_PREFIX_SIZE).also { p.get(it) })
        checkChunk(params.chunkSize)
        return Triple(start + rest, keyring, params)
    }

    fun readBlob(input: InputStream): Pair<ByteArray, Params> {
        val h = input.readFully(BLOB_HEADER_SIZE) ?: throw AutoFormatException.Damaged("short blob")
        if (!h.copyOfRange(0, 8).contentEquals(BLOB)) throw AutoFormatException.Damaged("not a blob")
        val b = ByteBuffer.wrap(h, 8, BLOB_HEADER_SIZE - 8)
        if ((b.short.toInt() and 0xFFFF) != VERSION) throw AutoFormatException.Unsupported()
        val params = Params(b.int, ByteArray(BackupCipher.NONCE_PREFIX_SIZE).also { b.get(it) })
        checkChunk(params.chunkSize)
        return h to params
    }

    private fun checkChunk(size: Int) {
        if (size !in BackupCipher.MIN_CHUNK_SIZE..BackupCipher.MAX_CHUNK_SIZE) throw AutoFormatException.Unsupported()
    }
}

/** Names in `communis-backups/` (#235). Anything else in the folder is never read or deleted. */
object AutoNames {
    const val FOLDER = "communis-backups"
    const val BLOBS = "blobs"
    const val KEYRING = "keyring.cmk"
    const val TEMP_PREFIX = ".tmp-"
    private const val BEFORE_RESTORE = "-before-restore"
    private val snapshot = Regex("""snap-(\d{8}-\d{6})(-before-restore)?\.cms""")
    private val blob = Regex("""[0-9a-f]{64}\.cmb""")
    private val stamp: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC)

    /** Names are UTC, so a clock change or a trip across time zones never reorders them. */
    fun snapshot(at: Instant, beforeRestore: Boolean = false) = "snap-${stamp.format(at)}${if (beforeRestore) BEFORE_RESTORE else ""}.cms"

    fun isSnapshot(name: String) = snapshot.matches(name)

    fun isBeforeRestore(name: String) = snapshot.matchEntire(name)?.groupValues?.get(2)?.isNotEmpty() == true

    fun blobFile(hex: String) = "$hex.cmb"

    fun isBlob(name: String) = blob.matches(name)

    fun isTemp(name: String) = name.startsWith(TEMP_PREFIX)

    fun temp(random: SecureRandom) = TEMP_PREFIX + ByteArray(8).also(random::nextBytes).toHex()
}

internal fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

private fun InputStream.readFully(n: Int): ByteArray? {
    val out = ByteArray(n)
    var got = 0
    while (got < n) {
        val r = read(out, got, n - got)
        if (r < 0) return null
        got += r
    }
    return out
}
