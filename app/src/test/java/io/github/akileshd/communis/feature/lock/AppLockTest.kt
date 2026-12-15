package io.github.akileshd.communis.feature.lock

import io.github.akileshd.communis.core.datastore.AppPreferencesRepository
import io.github.akileshd.communis.core.datastore.LockAfter
import io.github.akileshd.communis.feature.lock.data.AppLock
import io.github.akileshd.communis.feature.lock.domain.LockRules
import io.github.akileshd.communis.feature.lock.domain.LockSetting
import io.github.akileshd.communis.feature.lock.domain.LockView
import io.github.akileshd.communis.testing.InMemoryPreferences
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppLockTest {
    private var now = 0L

    private fun TestScope.lock(prefs: AppPreferencesRepository) = AppLock(prefs, { now }, backgroundScope).also { runCurrent() }

    private fun AppLock.view() = LockRules.view(setting.value, memory.value)

    @Test fun followsTheSettingAndTheLifecycle() = runTest(UnconfinedTestDispatcher()) {
        val prefs = AppPreferencesRepository(InMemoryPreferences())
        val lock = lock(prefs)
        assertEquals("lock off: open", LockView.Unlocked, lock.view())
        prefs.setAppLockEnabled(true)
        prefs.setLockAfter(LockAfter.ONE_MINUTE)
        runCurrent()
        assertEquals("turning it on doesn't lock straight away", LockView.Unlocked, lock.view())
        lock.onStop(changingConfigurations = false)
        now = 61_000
        lock.onStart()
        assertEquals(LockView.Locked, lock.view())
        lock.unlocked()
        assertEquals(LockView.Unlocked, lock.view())
        lock.opening()
        now += 100
        lock.onStop(changingConfigurations = false)
        now += 120_000
        lock.closed()
        lock.onStart()
        assertEquals("our own picker isn't leaving", LockView.Unlocked, lock.view())
    }

    @Test fun aColdStartWithTheLockOnIsLocked() = runTest(UnconfinedTestDispatcher()) {
        val prefs = AppPreferencesRepository(InMemoryPreferences())
        prefs.setAppLockEnabled(true)
        assertEquals(LockView.Locked, lock(prefs).view())
    }

    @Test fun aReadErrorShowsTryAgainAndRetryReadsAgain() = runTest(UnconfinedTestDispatcher()) {
        var fail = true
        val store = object : DataStore<Preferences> {
            val real = InMemoryPreferences()
            override val data: Flow<Preferences> = flow {
                if (fail) throw IOException("unreadable")
                real.data.collect { emit(it) }
            }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = real.updateData(transform)
        }
        val lock = lock(AppPreferencesRepository(store))
        assertEquals(LockSetting.ReadError, lock.setting.value)
        assertEquals(LockView.ReadError, lock.view())
        fail = false
        lock.retry()
        runCurrent()
        assertEquals(LockView.Unlocked, lock.view())
    }
}
