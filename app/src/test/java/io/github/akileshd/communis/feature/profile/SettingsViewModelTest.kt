package io.github.akileshd.communis.feature.profile

import io.github.akileshd.communis.core.datastore.AppPreferencesRepository
import io.github.akileshd.communis.core.datastore.LockAfter
import io.github.akileshd.communis.feature.lock.data.AppLock
import io.github.akileshd.communis.feature.lock.domain.LockRules
import io.github.akileshd.communis.feature.lock.domain.LockView
import io.github.akileshd.communis.feature.profile.ui.DebugRow
import io.github.akileshd.communis.feature.profile.ui.SettingsViewModel
import io.github.akileshd.communis.feature.voice.FakeMicPermission
import io.github.akileshd.communis.testing.inMemoryPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Profile → Voice notes (DECISIONS.md #122), App lock and Lock after (#183, #184, #191). */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val permission = FakeMicPermission(granted = true)
    private lateinit var prefs: AppPreferencesRepository
    private lateinit var lock: AppLock
    private var screenLock = true

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.vm(rows: Set<DebugRow> = emptySet()): SettingsViewModel {
        prefs = inMemoryPreferences()
        lock = AppLock(prefs, { 0L }, backgroundScope)
        return SettingsViewModel(prefs, permission, rows, lock, { screenLock }).also { vm ->
            backgroundScope.launch { vm.uiState.collect {} }
            advanceUntilIdle()
        }
    }

    @Test fun voiceNotesAreOnByDefault() = runTest(dispatcher) {
        val vm = vm()
        assertTrue(vm.uiState.value.loaded)
        assertTrue(vm.uiState.value.voiceNotesEnabled)
    }

    @Test fun turningOffSavesAndGivesThePermissionBack() = runTest(dispatcher) {
        val vm = vm()
        vm.setVoiceNotesEnabled(false, sdkInt = 37)
        advanceUntilIdle()
        assertFalse(prefs.preferences.first().voiceNotesEnabled)
        assertFalse(vm.uiState.value.voiceNotesEnabled)
        assertEquals(1, permission.revoked)
        vm.setVoiceNotesEnabled(true, sdkInt = 37)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.voiceNotesEnabled)
        assertEquals("turning on never revokes", 1, permission.revoked)
    }

    @Test fun noRevokeBelowApi33OrWhenNotGranted() = runTest(dispatcher) {
        val vm = vm()
        vm.setVoiceNotesEnabled(false, sdkInt = 32)
        advanceUntilIdle()
        assertEquals(0, permission.revoked)
        vm.setVoiceNotesEnabled(true, sdkInt = 37)
        advanceUntilIdle()
        permission.granted = false
        vm.setVoiceNotesEnabled(false, sdkInt = 37)
        advanceUntilIdle()
        assertEquals(0, permission.revoked)
        assertFalse(vm.uiState.value.voiceNotesEnabled)
    }

    @Test fun appLockIsOffByDefaultAndChangesOnlyAfterAPrompt() = runTest(dispatcher) {
        val vm = vm()
        assertFalse(vm.uiState.value.appLockEnabled)
        vm.onAppLockPromptResult(turnOn = true, success = false)
        advanceUntilIdle()
        assertFalse("a cancelled prompt changes nothing", prefs.preferences.first().appLockEnabled)
        vm.onAppLockPromptResult(turnOn = true, success = true)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.appLockEnabled)
        assertEquals("turning it on doesn't lock straight away", LockView.Unlocked, LockRules.view(lock.setting.value, lock.memory.value))
        vm.onAppLockPromptResult(turnOn = false, success = true)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.appLockEnabled)
    }

    @Test fun appLockNeedsAScreenLockToTurnOnButNotOff() = runTest(dispatcher) {
        screenLock = false
        val vm = vm()
        assertFalse(vm.uiState.value.hasScreenLock)
        vm.onAppLockPromptResult(turnOn = true, success = true)
        advanceUntilIdle()
        assertFalse(prefs.preferences.first().appLockEnabled)
        prefs.setAppLockEnabled(true)
        vm.onAppLockPromptResult(turnOn = false, success = true)
        advanceUntilIdle()
        assertFalse(prefs.preferences.first().appLockEnabled)
        screenLock = true
        vm.refreshScreenLock()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.hasScreenLock)
    }

    @Test fun lockAfterIsSaved() = runTest(dispatcher) {
        val vm = vm()
        assertEquals(LockAfter.IMMEDIATELY, vm.uiState.value.lockAfter)
        vm.setLockAfter(LockAfter.FIVE_MINUTES)
        advanceUntilIdle()
        assertEquals(LockAfter.FIVE_MINUTES, vm.uiState.value.lockAfter)
    }

    @Test fun debugRowsAreSortedAndEmptyByDefault() = runTest(dispatcher) {
        assertTrue(vm().debugRows.isEmpty())
        val rows = setOf(DebugRow("b") { error("unused") }, DebugRow("a") { error("unused") })
        assertEquals(listOf("a", "b"), vm(rows).debugRows.map { it.label })
    }
}
