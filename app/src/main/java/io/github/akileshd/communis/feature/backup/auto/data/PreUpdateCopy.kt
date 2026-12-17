package io.github.akileshd.communis.feature.backup.auto.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.core.database.CommunisDatabase
import io.github.akileshd.communis.core.database.OpenHooks
import io.github.akileshd.communis.core.datastore.UpdatePreferencesRepository
import io.github.akileshd.communis.feature.updates.data.InstalledVersion
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.ZoneId
import javax.inject.Inject

/**
 * Before an update's first open (#237): when the installed versionCode is higher than the stored
 * `lastSeenVersionCode` (#208; none on a fresh install), the still-encrypted `communis.db`, `-wal`
 * and `-shm` are copied into `noBackupFilesDir/pre-update/<oldVersionCode>/` so a fixed release can
 * migrate from them if this one's migration is wrong. Only the latest copy is kept; it is deleted
 * after clean starts on 7 different days. The key file stays where it is and opens the copy.
 */
class PreUpdateCopy internal constructor(
    private val databaseFile: File,
    private val root: File,
    private val updates: suspend () -> Long?,
    private val installedCode: Long,
    private val prefs: AutoBackupPreferences,
    private val clock: Clock,
    private val zone: ZoneId,
) : OpenHooks {
    @Inject constructor(
        @ApplicationContext context: Context,
        updates: UpdatePreferencesRepository,
        installed: InstalledVersion,
        prefs: AutoBackupPreferences,
        clock: Clock,
        zone: ZoneId,
    ) : this(
        context.getDatabasePath(CommunisDatabase.NAME), File(context.noBackupFilesDir, DIR), { updates.current().lastSeenVersionCode },
        installed.code, prefs, clock, zone,
    )

    override suspend fun beforeOpen() {
        val last = updates() ?: return
        if (installedCode <= last || !databaseFile.exists()) return
        val target = File(root, last.toString())
        // A second start before a clean one (a failed migration) keeps the first, true copy.
        if (target.exists()) return
        val temp = File(root, ".tmp-$last")
        temp.deleteRecursively()
        try {
            if (!temp.mkdirs()) throw IOException("cannot make the copy folder")
            SUFFIXES.forEach { s ->
                val from = File(databaseFile.path + s)
                if (from.exists()) from.copyTo(File(temp, databaseFile.name + s), overwrite = true)
            }
            if (!temp.renameTo(target)) throw IOException("cannot finish the copy")
            root.listFiles()?.filter { it.name != target.name }?.forEach { it.deleteRecursively() }
        } catch (e: IOException) {
            // The update goes on without a copy; a half copy never stays behind.
            temp.deleteRecursively()
        }
    }

    override suspend fun afterCleanStart() {
        val day = clock.instant().atZone(zone).toLocalDate().toEpochDay()
        val days = prefs.countCleanStartDay(installedCode, day)
        // The first clean start on a new version makes the next background run due (#237).
        if (days == 1) prefs.setUpdateRunPending(true)
        if (days >= KEEP_DAYS) root.listFiles()?.forEach { it.deleteRecursively() }
    }

    companion object {
        const val DIR = "pre-update"
        const val KEEP_DAYS = 7
        private val SUFFIXES = listOf("", "-wal", "-shm")
    }
}
