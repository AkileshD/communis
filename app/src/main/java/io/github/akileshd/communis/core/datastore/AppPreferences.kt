package io.github.akileshd.communis.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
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
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Settings → Voice notes (DECISIONS.md #122): shows the mic. Default on. */
    val voiceNotesEnabled: Boolean = true,
    /** The mic permission has been asked once; after a denial the app never asks again by itself. */
    val micPermissionAsked: Boolean = false,
)

/** Light/dark choice from the Home header switch (DECISIONS.md #103). SYSTEM until first switched. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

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
                // Unknown stored values fall back to following the system (harmless, unlike app lock).
                themeMode = ThemeMode.entries.firstOrNull { it.name == prefs[THEME_MODE] } ?: ThemeMode.SYSTEM,
                voiceNotesEnabled = prefs[VOICE_NOTES_ENABLED] ?: true,
                micPermissionAsked = prefs[MIC_PERMISSION_ASKED] ?: false,
            )
        }
        .distinctUntilChanged()

    suspend fun setAppLockEnabled(enabled: Boolean) {
        dataStore.edit { it[APP_LOCK_ENABLED] = enabled }
    }

    suspend fun setImageSearchEnabled(enabled: Boolean) {
        dataStore.edit { it[IMAGE_SEARCH_ENABLED] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[THEME_MODE] = mode.name }
    }

    suspend fun setVoiceNotesEnabled(enabled: Boolean) {
        dataStore.edit { it[VOICE_NOTES_ENABLED] = enabled }
    }

    suspend fun setMicPermissionAsked() {
        dataStore.edit { it[MIC_PERMISSION_ASKED] = true }
    }

    private companion object {
        // Keys are persisted: never rename.
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val IMAGE_SEARCH_ENABLED = booleanPreferencesKey("image_search_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val VOICE_NOTES_ENABLED = booleanPreferencesKey("voice_notes_enabled")
        val MIC_PERMISSION_ASKED = booleanPreferencesKey("mic_permission_asked")
    }
}
