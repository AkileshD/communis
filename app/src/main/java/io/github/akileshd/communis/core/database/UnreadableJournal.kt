package io.github.akileshd.communis.core.database

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.core.database.di.DatabaseModule
import io.github.akileshd.communis.core.storage.AppImageStore
import io.github.akileshd.communis.core.storage.audio.AppAudioStore
import io.github.akileshd.communis.core.storage.drawing.AppDrawingStore
import java.io.File
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Key-loss restore (DECISIONS.md #195, #199 b): sets the journal that can't be opened aside so a new
 * one can start, deleting nothing (#44). The database (+ `-wal`, `-shm`, `-journal`), the old key
 * file and the media folders move into `noBackupFilesDir/unreadable-<millis>/`; the media move too,
 * or the orphan sweep would remove them once the new journal doesn't name them.
 */
@Singleton
class UnreadableJournal @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: CommunisDatabase,
    private val clock: Clock,
) {
    /** False when anything couldn't be moved; then no new journal may be opened over it. */
    fun moveAside(): Boolean {
        // Drop the helper (and any passphrase it kept) before its files move.
        db.openHelper.close()
        val aside = File(context.noBackupFilesDir, "$PREFIX${clock.millis()}")
        if (!aside.mkdirs()) return false
        val dbFile = context.getDatabasePath(CommunisDatabase.NAME)
        val moves = buildList {
            // The key first: with the key gone and the database still there, the gate still says key loss.
            add(File(context.noBackupFilesDir, DatabaseModule.KEY_FILE) to File(aside, DatabaseModule.KEY_FILE))
            DB_SUFFIXES.forEach { s -> add(File(dbFile.path + s) to File(aside, dbFile.name + s)) }
            MEDIA_DIRS.forEach { d -> add(File(context.filesDir, d) to File(aside, d)) }
        }
        return moves.all { (from, to) -> !from.exists() || from.renameTo(to) }
    }

    private companion object {
        const val PREFIX = "unreadable-"
        val DB_SUFFIXES = listOf("", "-wal", "-shm", "-journal")
        val MEDIA_DIRS = listOf(AppImageStore.IMAGES_DIR, AppAudioStore.AUDIO_DIR, AppDrawingStore.DRAWINGS_DIR)
    }
}
