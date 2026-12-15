package io.github.akileshd.communis.feature.updates

import io.github.akileshd.communis.core.datastore.UpdatePreferencesRepository
import io.github.akileshd.communis.core.network.update.FakeConnection
import io.github.akileshd.communis.core.network.update.UpdateChecker
import io.github.akileshd.communis.feature.updates.data.InstalledVersion
import io.github.akileshd.communis.feature.updates.data.UpdateCoordinator
import io.github.akileshd.communis.feature.updates.ui.UpdateSheetUi
import io.github.akileshd.communis.feature.updates.ui.UpdateSheetsViewModel
import io.github.akileshd.communis.testing.InMemoryPreferences
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateSheetsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val prefs = UpdatePreferencesRepository(InMemoryPreferences())
    private val clock = Clock.fixed(Instant.ofEpochMilli(1_800_000_000_000L), ZoneOffset.UTC)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.session(code: Long = 10000, name: String = "1.0.0", whatsNew: String = "- Better covers"): Pair<UpdateSheetsViewModel, UpdateCoordinator> {
        val installed = InstalledVersion(name, code)
        val coordinator = UpdateCoordinator(UpdateChecker({ FakeConnection(it) }, {}, dispatcher), prefs, installed, clock, backgroundScope)
        return UpdateSheetsViewModel(coordinator, prefs, installed, { whatsNew }) to coordinator
    }

    @Test fun aFreshInstallShowsNothingUntilTheFirstEntry() = runTest(dispatcher) {
        prefs.initLastSeenVersionCode(10000)
        prefs.countLaunch()
        val (vm, _) = session()
        vm.onHomeContent(hasAnyEntry = false)
        advanceUntilIdle()
        assertNull(vm.sheet.value)
        vm.onHomeContent(hasAnyEntry = true)
        advanceUntilIdle()
        assertEquals(UpdateSheetUi.Question, vm.sheet.value)
    }

    @Test fun notNowIsNeverAskedAgain() = runTest(dispatcher) {
        prefs.initLastSeenVersionCode(10000)
        val (vm, _) = session()
        vm.onHomeContent(hasAnyEntry = true)
        advanceUntilIdle()
        vm.onNotNow()
        advanceUntilIdle()
        assertNull(vm.sheet.value)
        assertTrue(prefs.current().questionAnswered)
        assertEquals(false, prefs.current().checkEnabled)
        val (next, _) = session()
        next.onHomeContent(hasAnyEntry = true)
        advanceUntilIdle()
        assertNull(next.sheet.value)
    }

    @Test fun whatsNewOnceAfterAnUpdateThenNothingElseThisSession() = runTest(dispatcher) {
        prefs.initLastSeenVersionCode(10000)
        val (vm, coordinator) = session(code = 10100, name = "1.1.0")
        vm.onHomeContent(hasAnyEntry = true)
        advanceUntilIdle()
        assertEquals(UpdateSheetUi.WhatsNew("1.1.0", "- Better covers"), vm.sheet.value)
        assertEquals(10100L, prefs.current().lastSeenVersionCode)
        vm.onWhatsNewDone()
        advanceUntilIdle()
        // The question is due too, but it waits for the next session.
        assertNull(vm.sheet.value)
        assertTrue(coordinator.sheetShownThisSession)
    }

    @Test fun laterDismissesThatVersion() = runTest(dispatcher) {
        prefs.initLastSeenVersionCode(10000)
        prefs.answerQuestion(checkDaily = true)
        prefs.recordSuccess(1L, "1.1.0")
        val (vm, _) = session()
        vm.onHomeContent(hasAnyEntry = true)
        advanceUntilIdle()
        assertEquals(UpdateSheetUi.Prompt("1.1.0"), vm.sheet.value)
        vm.onPromptClosed("1.1.0", dismissed = true)
        advanceUntilIdle()
        assertEquals("1.1.0", prefs.current().dismissedVersion)
    }
}
