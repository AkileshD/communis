package io.github.akileshd.communis.core.crypto

import androidx.core.util.AtomicFile
import java.io.File
import java.io.IOException
import java.security.SecureRandom

/**
 * Owns the random 256-bit database key (ARCHITECTURE.md -> Encryption -> Database key).
 *
 * First run: generate the key, wrap it with [wrapper], write the wrapped form atomically to
 * [keyFile], and only then let the database be created. Later runs: read and unwrap.
 *
 * Never deletes or replaces an existing database or key file: if the key can't be recovered the
 * database is unrecoverable, and that decision belongs to the user (restore from backup).
 */
class DatabaseKeyManager(
    private val keyFile: File,
    private val databaseFile: File,
    private val wrapper: KeyWrapper,
    private val random: SecureRandom,
) {
    /**
     * Returns the raw key. The caller owns the array and should zero it when done.
     * @throws DatabaseKeyException
     */
    @Synchronized
    fun getOrCreateKey(): ByteArray {
        if (keyFile.exists()) return readKey()
        if (databaseFile.exists()) throw DatabaseKeyException.KeyFileMissing()
        return createKey()
    }

    private fun readKey(): ByteArray {
        val bytes = try {
            AtomicFile(keyFile).readFully()
        } catch (e: IOException) {
            throw DatabaseKeyException.KeyFileUnreadable(e)
        }
        val wrapped = WrappedKeyCodec.decode(bytes) ?: throw DatabaseKeyException.KeyFileUnreadable(null)
        val key = try {
            wrapper.unwrap(wrapped)
        } catch (e: KeyWrapException) {
            throw DatabaseKeyException.KeyUnavailable(e)
        }
        if (key.size != WrappedKeyCodec.KEY_BYTES) {
            key.fill(0)
            throw DatabaseKeyException.KeyFileUnreadable(null)
        }
        return key
    }

    private fun createKey(): ByteArray {
        val key = ByteArray(WrappedKeyCodec.KEY_BYTES).also(random::nextBytes)
        try {
            val encoded = WrappedKeyCodec.encode(wrapper.wrap(key))
            keyFile.parentFile?.mkdirs()
            val atomic = AtomicFile(keyFile)
            val out = atomic.startWrite()
            try {
                out.write(encoded)
                atomic.finishWrite(out)
            } catch (e: IOException) {
                atomic.failWrite(out)
                throw e
            }
        } catch (e: KeyWrapException) {
            key.fill(0)
            throw DatabaseKeyException.KeyUnavailable(e)
        } catch (e: IOException) {
            key.fill(0)
            throw DatabaseKeyException.KeyFileUnwritable(e)
        }
        return key
    }
}

/** Why the database key could not be produced. None of these may be "fixed" by deleting data. */
sealed class DatabaseKeyException(message: String, cause: Throwable?) : Exception(message, cause) {
    /** A database exists but its wrapped key file is gone. */
    class KeyFileMissing : DatabaseKeyException("database exists but key file is missing", null)

    /** The key file exists but is corrupt or in an unknown format. */
    class KeyFileUnreadable(cause: Throwable?) : DatabaseKeyException("key file unreadable", cause)

    /** Could not write the new key file. */
    class KeyFileUnwritable(cause: Throwable) : DatabaseKeyException("key file unwritable", cause)

    /** The Keystore wrapping key is missing, invalidated, or failed to decrypt. */
    class KeyUnavailable(cause: KeyWrapException) : DatabaseKeyException("wrapping key unavailable", cause)
}
