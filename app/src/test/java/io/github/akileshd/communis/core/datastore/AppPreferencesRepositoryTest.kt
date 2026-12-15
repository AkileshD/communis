package io.github.akileshd.communis.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class AppPreferencesRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun TestScope.repository(file: File) = AppPreferencesRepository(
        PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        ),
    )

    @Test fun defaultsAreOff() = runTest(UnconfinedTestDispatcher()) {
        val repo = repository(File(tmp.root, "a.preferences_pb"))
        assertEquals(AppPreferences(appLockEnabled = false, imageSearchEnabled = false), repo.preferences.first())
    }

    @Test fun writesPersist() = runTest(UnconfinedTestDispatcher()) {
        val repo = repository(File(tmp.root, "b.preferences_pb"))
        repo.setImageSearchEnabled(true)
        repo.setAppLockEnabled(true)
        assertEquals(AppPreferences(appLockEnabled = true, imageSearchEnabled = true), repo.preferences.first())
        repo.setImageSearchEnabled(false)
        assertEquals(AppPreferences(appLockEnabled = true, imageSearchEnabled = false), repo.preferences.first())
    }

    @Test fun lockAfterIsImmediatelyUntilChosenAndLastBackupIsUnset() = runTest(UnconfinedTestDispatcher()) {
        val repo = repository(File(tmp.root, "d.preferences_pb"))
        assertEquals(LockAfter.IMMEDIATELY, repo.preferences.first().lockAfter)
        assertEquals(null, repo.preferences.first().lastBackupAtMillis)
        repo.setLockAfter(LockAfter.ONE_MINUTE)
        repo.setLastBackupAt(1_700_000_000_000L)
        assertEquals(LockAfter.ONE_MINUTE, repo.preferences.first().lockAfter)
        assertEquals(1_700_000_000_000L, repo.preferences.first().lastBackupAtMillis)
    }

    @Test fun anUnknownLockAfterLocksSoonest() = runTest(UnconfinedTestDispatcher()) {
        val file = File(tmp.root, "e.preferences_pb")
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
        store.edit { it[stringPreferencesKey("lock_after")] = "TEN_YEARS" }
        assertEquals(LockAfter.IMMEDIATELY, AppPreferencesRepository(store).preferences.first().lockAfter)
    }

    @Test fun themeFollowsSystemUntilChosen() = runTest(UnconfinedTestDispatcher()) {
        val repo = repository(File(tmp.root, "c.preferences_pb"))
        assertEquals(ThemeMode.SYSTEM, repo.preferences.first().themeMode)
        repo.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, repo.preferences.first().themeMode)
        repo.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, repo.preferences.first().themeMode)
    }
}
