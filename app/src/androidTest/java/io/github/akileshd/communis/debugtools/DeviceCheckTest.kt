package io.github.akileshd.communis.debugtools

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.appContext
import io.github.akileshd.communis.core.database.di.DatabaseModule
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.domain.model.EntryContent
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Helpers for the automatic-backup device checks (B10), run against the installed debug app. Each is
 * skipped unless asked for:
 * - `-e seed touch` writes one short entry, so the journal changes and the next backup writes a snapshot;
 * - `-e seed revoke` lets go of every folder permission the app holds, as a phone that lost it would.
 *
 * `adb shell am instrument -w -e class io.github.akileshd.communis.debugtools.DeviceCheckTest -e seed touch io.github.akileshd.communis.debug.test/androidx.test.runner.AndroidJUnitRunner`
 */
@RunWith(AndroidJUnit4::class)
class DeviceCheckTest {
    private val seed get() = InstrumentationRegistry.getArguments().getString("seed")

    @Test fun touch() = runBlocking<Unit> {
        assumeTrue(seed == "touch")
        val db = DatabaseModule.provideDatabase(appContext, DatabaseModule.provideDatabaseKeyManager(appContext))
        RoomEntryRepository(db, Clock.systemDefaultZone(), UuidIdGenerator())
            .create(EntryContent("Device check", "An entry written for the backup check.", LocalDate.now()))
        db.close()
    }

    @Test fun revoke() {
        assumeTrue(seed == "revoke")
        val resolver = appContext.contentResolver
        resolver.persistedUriPermissions.forEach {
            resolver.releasePersistableUriPermission(it.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        assertTrue(resolver.persistedUriPermissions.isEmpty())
    }
}
