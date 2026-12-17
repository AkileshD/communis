package io.github.akileshd.communis.feature.backup.auto

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.akileshd.communis.feature.backup.auto.data.AutoBackupPreferences
import io.github.akileshd.communis.feature.backup.auto.data.PreUpdateCopy
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PreUpdateCopyTest {
    @get:Rule val tmp = TemporaryFolder()

    private val clock = DayClock()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs by lazy { AutoBackupPreferences(PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "auto.preferences_pb") }) }
    private val db by lazy { File(tmp.newFolder("databases"), "communis.db").apply { writeText("journal at 1.0.0") } }
    private val root by lazy { File(tmp.root, "pre-update") }
    private var lastSeen: Long? = 10000

    @After fun tearDown() = scope.cancel()

    private fun copy(installed: Long = 10100) = PreUpdateCopy(db, root, { lastSeen }, installed, prefs, clock, ZoneOffset.UTC)

    @Test fun anUpdateCopiesTheDatabaseOnceAndKeepsOnlyTheLatest() = runTest {
        File(db.path + "-wal").writeText("wal")
        File(root, "9000").mkdirs()
        copy().beforeOpen()
        assertEquals("journal at 1.0.0", File(root, "10000/communis.db").readText())
        assertEquals("wal", File(root, "10000/communis.db-wal").readText())
        assertFalse(File(root, "9000").exists())
        // A start after a failed migration keeps the first, true copy.
        db.writeText("half migrated")
        copy().beforeOpen()
        assertEquals("journal at 1.0.0", File(root, "10000/communis.db").readText())
    }

    @Test fun noCopyOnAFreshInstallOrTheSameVersion() = runTest {
        lastSeen = null
        copy().beforeOpen()
        lastSeen = 10100
        copy().beforeOpen()
        assertFalse(root.exists() && root.list().orEmpty().isNotEmpty())
    }

    @Test fun cleanStartsOnSevenDifferentDaysDeleteTheCopy() = runTest {
        copy().beforeOpen()
        assertTrue(File(root, "10000").exists())
        copy().afterCleanStart()
        assertTrue(prefs.current().updateRunPending)
        copy().afterCleanStart() // the same day counts once
        repeat(5) {
            clock.nextDay()
            copy().afterCleanStart()
        }
        assertTrue("six days keep it", File(root, "10000").exists())
        clock.nextDay()
        copy().afterCleanStart()
        assertFalse(File(root, "10000").exists())
    }

    private class DayClock : Clock() {
        private var now = Instant.parse("2026-12-17T10:00:00Z")
        fun nextDay() {
            now = now.plusSeconds(86_400)
        }
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
    }
}
