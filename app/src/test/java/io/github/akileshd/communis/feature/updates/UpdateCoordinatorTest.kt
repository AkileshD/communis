package io.github.akileshd.communis.feature.updates

import io.github.akileshd.communis.core.datastore.UpdatePreferencesRepository
import io.github.akileshd.communis.core.network.update.FakeConnection
import io.github.akileshd.communis.core.network.update.UpdateCheckResult
import io.github.akileshd.communis.core.network.update.UpdateChecker
import io.github.akileshd.communis.core.network.update.UpdateFailure
import io.github.akileshd.communis.feature.updates.data.InstalledVersion
import io.github.akileshd.communis.feature.updates.data.UpdateCoordinator
import io.github.akileshd.communis.feature.updates.domain.UpdateSchedule
import io.github.akileshd.communis.testing.InMemoryPreferences
import java.io.IOException
import java.net.URL
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateCoordinatorTest {
    private val dispatcher = StandardTestDispatcher()
    private val prefs = UpdatePreferencesRepository(InMemoryPreferences())
    private var nowMillis = 1_800_000_000_000L
    private var requests = 0
    private var answer: (URL) -> FakeConnection = { FakeConnection(it) }

    private val clock = object : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant(): Instant = Instant.ofEpochMilli(nowMillis)
    }

    private fun TestScope.coordinator(installed: String = "1.0.0", code: Long = 10000) = UpdateCoordinator(
        checker = UpdateChecker({ url -> requests++; answer(url) }, {}, dispatcher),
        prefs = prefs,
        installed = InstalledVersion(installed, code),
        clock = clock,
        scope = backgroundScope,
    )

    @Test fun theDailyCheckRunsOnlyWhenOnAndDue() = runTest(dispatcher) {
        val c = coordinator()
        assertNull(c.checkIfDue())
        assertEquals(0, requests)
        prefs.answerQuestion(checkDaily = true)
        assertTrue(c.checkIfDue() is UpdateCheckResult.Latest)
        assertEquals(1, requests)
        nowMillis += UpdateSchedule.INTERVAL_MILLIS - 1
        assertNull(c.checkIfDue())
        nowMillis += 1
        c.checkIfDue()
        assertEquals(2, requests)
    }

    @Test fun aNewerVersionIsStored() = runTest(dispatcher) {
        val c = coordinator()
        c.checkNow()
        val p = prefs.current()
        assertEquals("1.1.0", p.latestKnownVersion)
        assertEquals(nowMillis, p.lastSuccessAtMillis)
    }

    @Test fun theSameOrOlderVersionIsNotStored() = runTest(dispatcher) {
        coordinator(installed = "1.1.0", code = 10100).checkNow()
        assertNull(prefs.current().latestKnownVersion)
        assertEquals(nowMillis, prefs.current().lastSuccessAtMillis)
    }

    @Test fun checkNowWorksWithTheDailyCheckOff() = runTest(dispatcher) {
        val c = coordinator()
        assertTrue(c.checkNow() is UpdateCheckResult.Latest)
        assertEquals(1, requests)
    }

    @Test fun aFailureStillStartsTheNext24HoursAndStoresNothing() = runTest(dispatcher) {
        answer = { FakeConnection(it, code = 404) }
        prefs.answerQuestion(checkDaily = true)
        val c = coordinator()
        assertEquals(UpdateCheckResult.Failed(UpdateFailure.Http), c.checkIfDue())
        val p = prefs.current()
        assertEquals(nowMillis, p.lastCheckAtMillis)
        assertNull(p.lastSuccessAtMillis)
        assertNull(p.latestKnownVersion)
        // No retry: the next check waits a day.
        nowMillis += 60_000
        assertNull(c.checkIfDue())
        assertEquals(1, requests)
    }

    @Test fun aNetworkErrorIsQuiet() = runTest(dispatcher) {
        answer = { throw IOException("no route") }
        assertEquals(UpdateCheckResult.Failed(UpdateFailure.Network), coordinator().checkNow())
    }

    @Test fun theLaunchIsCountedOncePerProcessAndAFreshInstallRecordsItsCode() = runTest(dispatcher) {
        val c = coordinator()
        c.onJournalShown()
        c.onJournalShown()
        // The coordinator works in the app scope (backgroundScope here), which advanceUntilIdle leaves alone.
        runCurrent()
        assertEquals(1, prefs.current().launchCount)
        assertEquals(10000L, prefs.current().lastSeenVersionCode)
        // The stored code isn't overwritten by a later version starting up: What's new needs the old one.
        coordinator(installed = "1.1.0", code = 10100).onJournalShown()
        runCurrent()
        assertEquals(10000L, prefs.current().lastSeenVersionCode)
        assertEquals(2, prefs.current().launchCount)
    }

    @Test fun oneSheetPerSession() = runTest(dispatcher) {
        val c = coordinator()
        assertTrue(c.claimSheet())
        assertTrue(c.sheetShownThisSession)
        assertEquals(false, c.claimSheet())
    }

    @Test fun theQuestionIsAnsweredOnceEitherWay() = runTest(dispatcher) {
        prefs.answerQuestion(checkDaily = false)
        val p = prefs.current()
        assertTrue(p.questionAnswered)
        assertEquals(false, p.checkEnabled)
    }
}
