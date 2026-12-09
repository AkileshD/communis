package io.github.akileshd.communis.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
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

    @Test fun themeFollowsSystemUntilChosen() = runTest(UnconfinedTestDispatcher()) {
        val repo = repository(File(tmp.root, "c.preferences_pb"))
        assertEquals(ThemeMode.SYSTEM, repo.preferences.first().themeMode)
        repo.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, repo.preferences.first().themeMode)
        repo.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, repo.preferences.first().themeMode)
    }
}
