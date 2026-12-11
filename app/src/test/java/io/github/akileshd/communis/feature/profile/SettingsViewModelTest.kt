package io.github.akileshd.communis.feature.profile

import io.github.akileshd.communis.core.datastore.AppPreferencesRepository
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

/** Profile → Voice notes (DECISIONS.md #122). */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val permission = FakeMicPermission(granted = true)
    private lateinit var prefs: AppPreferencesRepository

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.vm(rows: Set<DebugRow> = emptySet()): SettingsViewModel {
        prefs = inMemoryPreferences()
        return SettingsViewModel(prefs, permission, rows).also { vm ->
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

    @Test fun debugRowsAreSortedAndEmptyByDefault() = runTest(dispatcher) {
        assertTrue(vm().debugRows.isEmpty())
        val rows = setOf(DebugRow("b") { error("unused") }, DebugRow("a") { error("unused") })
        assertEquals(listOf("a", "b"), vm(rows).debugRows.map { it.label })
    }
}
