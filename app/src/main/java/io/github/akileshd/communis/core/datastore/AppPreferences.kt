package io.github.akileshd.communis.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Non-sensitive app settings (ARCHITECTURE.md -> Storage). Nothing secret goes in here.
 * Defaults are the decided ones: app lock off (DECISIONS.md #7), image search off (#16).
 */
data class AppPreferences(
    val appLockEnabled: Boolean = false,
    val imageSearchEnabled: Boolean = false,
)

/**
 * Read errors are not swallowed into defaults: falling back to "lock off" on a read failure
 * would be unsafe.
 */
class AppPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val preferences: Flow<AppPreferences> = dataStore.data
        .map { prefs ->
            AppPreferences(
                appLockEnabled = prefs[APP_LOCK_ENABLED] ?: false,
                imageSearchEnabled = prefs[IMAGE_SEARCH_ENABLED] ?: false,
            )
        }
        .distinctUntilChanged()

    suspend fun setAppLockEnabled(enabled: Boolean) {
        dataStore.edit { it[APP_LOCK_ENABLED] = enabled }
    }

    suspend fun setImageSearchEnabled(enabled: Boolean) {
        dataStore.edit { it[IMAGE_SEARCH_ENABLED] = enabled }
    }

    private companion object {
        // Keys are persisted: never rename.
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val IMAGE_SEARCH_ENABLED = booleanPreferencesKey("image_search_enabled")
    }
}
