package io.github.akileshd.communis.core.database

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/**
 * Opens the Room database through SQLCipher (ARCHITECTURE.md -> Storage).
 *
 * The key is fetched lazily, on the first real open (Room does that off the main thread), not
 * when the database object is built. [rawKey] must return a fresh 32-byte array; it is converted
 * to SQLCipher's raw-key form (no extra KDF: the key is already random) and zeroed. SQLCipher keeps
 * its copy for as long as the database is open (its connection pool reopens connections), and that
 * copy is zeroed on [SupportSQLiteOpenHelper.close].
 */
class EncryptedOpenHelperFactory(
    private val rawKey: () -> ByteArray,
) : SupportSQLiteOpenHelper.Factory {

    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper =
        LazyKeyOpenHelper(configuration, rawKey)

    private class LazyKeyOpenHelper(
        private val configuration: SupportSQLiteOpenHelper.Configuration,
        private val rawKey: () -> ByteArray,
    ) : SupportSQLiteOpenHelper {
        private var delegate: SupportSQLiteOpenHelper? = null
        private var passphrase: ByteArray? = null
        private var writeAheadLogging: Boolean? = null

        override val databaseName: String? get() = configuration.name

        override val writableDatabase: SupportSQLiteDatabase get() = delegate().writableDatabase

        override val readableDatabase: SupportSQLiteDatabase get() = delegate().readableDatabase

        @Synchronized
        override fun setWriteAheadLoggingEnabled(enabled: Boolean) {
            writeAheadLogging = enabled
            delegate?.setWriteAheadLoggingEnabled(enabled)
        }

        @Synchronized
        override fun close() {
            delegate?.close()
            delegate = null
            passphrase?.fill(0)
            passphrase = null
        }

        @Synchronized
        private fun delegate(): SupportSQLiteOpenHelper {
            delegate?.let { return it }
            SqlCipherLibrary.ensureLoaded()
            val key = rawKey()
            val pass = try {
                SqlCipherKey.rawKeyPassphrase(key)
            } finally {
                key.fill(0)
            }
            passphrase = pass
            val helper = SupportOpenHelperFactory(pass, null, false).create(configuration.withoutDeleteOnCorruption())
            writeAheadLogging?.let(helper::setWriteAheadLoggingEnabled)
            delegate = helper
            return helper
        }
    }
}

/**
 * The default [SupportSQLiteOpenHelper.Callback.onCorruption] deletes the database file, and the
 * SQLite open path calls it on SQLITE_NOTADB, which is also what a wrong key looks like. The app
 * must never delete the journal (DECISIONS.md #44, #55), so corruption is reported, never "fixed".
 */
internal fun SupportSQLiteOpenHelper.Configuration.withoutDeleteOnCorruption(): SupportSQLiteOpenHelper.Configuration =
    SupportSQLiteOpenHelper.Configuration(
        context = context,
        name = name,
        callback = NoDeleteCallback(callback),
        useNoBackupDirectory = useNoBackupDirectory,
        allowDataLossOnRecovery = false,
    )

private class NoDeleteCallback(
    private val delegate: SupportSQLiteOpenHelper.Callback,
) : SupportSQLiteOpenHelper.Callback(delegate.version) {
    override fun onConfigure(db: SupportSQLiteDatabase) = delegate.onConfigure(db)
    override fun onCreate(db: SupportSQLiteDatabase) = delegate.onCreate(db)
    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
        delegate.onUpgrade(db, oldVersion, newVersion)
    override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
        delegate.onDowngrade(db, oldVersion, newVersion)
    override fun onOpen(db: SupportSQLiteDatabase) = delegate.onOpen(db)

    /** Deliberately keeps the file. The open then fails and the UI explains it (key-loss screen). */
    override fun onCorruption(db: SupportSQLiteDatabase) = Unit
}

/** SQLCipher raw-key passphrase: ASCII `x'<64 hex digits>'`, which skips SQLCipher's PBKDF2. */
object SqlCipherKey {
    private val HEX = "0123456789ABCDEF".toByteArray(Charsets.US_ASCII)

    fun rawKeyPassphrase(key: ByteArray): ByteArray {
        require(key.size == 32) { "SQLCipher raw key must be 32 bytes" }
        val out = ByteArray(2 + key.size * 2 + 1)
        out[0] = 'x'.code.toByte()
        out[1] = '\''.code.toByte()
        key.forEachIndexed { i, b ->
            val v = b.toInt() and 0xFF
            out[2 + i * 2] = HEX[v ushr 4]
            out[3 + i * 2] = HEX[v and 0x0F]
        }
        out[out.size - 1] = '\''.code.toByte()
        return out
    }
}

object SqlCipherLibrary {
    private val loaded by lazy { System.loadLibrary("sqlcipher") }

    fun ensureLoaded() = loaded
}
