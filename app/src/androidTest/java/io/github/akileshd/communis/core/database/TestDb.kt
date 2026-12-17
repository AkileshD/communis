package io.github.akileshd.communis.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

val appContext: Context get() = ApplicationProvider.getApplicationContext()

fun fixedKey(seed: Int = 7): ByteArray = ByteArray(32) { (it * 31 + seed).toByte() }

fun encryptedFactory(seed: Int = 7) = EncryptedOpenHelperFactory { fixedKey(seed) }

fun inMemoryEncryptedDb(): CommunisDatabase =
    Room.inMemoryDatabaseBuilder(appContext, CommunisDatabase::class.java)
        .openHelperFactory(encryptedFactory())
        .addCallback(ComfortPile.callback).addCallback(Diaries.callback)
        .build()

/** Millisecond clock that the test advances by hand. */
class MutableClock(var now: Instant = Instant.parse("2026-12-08T10:00:00Z")) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId?): Clock = this
    override fun instant(): Instant = now
    fun advance(seconds: Long) {
        now = now.plus(seconds, ChronoUnit.SECONDS)
    }
}

/**
 * A context whose filesDir and cacheDir are fresh folders under the real cacheDir, so storage
 * tests (and sweeps) never see the app's own files: the debug app on the owner's phone keeps
 * real test entries.
 */
class SandboxContext(name: String) : android.content.ContextWrapper(appContext) {
    val root = java.io.File(appContext.cacheDir, "sandbox-$name").apply { deleteRecursively() }
    private val files = java.io.File(root, "files").apply { mkdirs() }
    private val cache = java.io.File(root, "cache").apply { mkdirs() }
    override fun getFilesDir(): java.io.File = files
    override fun getCacheDir(): java.io.File = cache
    fun delete() = root.deleteRecursively()
}
