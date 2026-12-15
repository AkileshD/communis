package io.github.akileshd.communis.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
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
    /** Settings → Lock after (DECISIONS.md #184). Default Immediately. */
    val lockAfter: LockAfter = LockAfter.IMMEDIATELY,
    /** Wall-clock millis of the last finished backup export (#186); null = none yet. */
    val lastBackupAtMillis: Long? = null,
)

/** How long the app may be away before the lock comes down again (DECISIONS.md #184). */
enum class LockAfter(val millis: Long) {
    IMMEDIATELY(0L),
    ONE_MINUTE(60_000L),
    FIVE_MINUTES(300_000L),
}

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
                // An unknown stored value locks soonest: the safe side.
                lockAfter = LockAfter.entries.firstOrNull { it.name == prefs[LOCK_AFTER] } ?: LockAfter.IMMEDIATELY,
                lastBackupAtMillis = prefs[LAST_BACKUP_AT],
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

    suspend fun setLockAfter(lockAfter: LockAfter) {
        dataStore.edit { it[LOCK_AFTER] = lockAfter.name }
    }

    suspend fun setLastBackupAt(millis: Long) {
        dataStore.edit { it[LAST_BACKUP_AT] = millis }
    }

    private companion object {
        // Keys are persisted: never rename.
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val IMAGE_SEARCH_ENABLED = booleanPreferencesKey("image_search_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val VOICE_NOTES_ENABLED = booleanPreferencesKey("voice_notes_enabled")
        val MIC_PERMISSION_ASKED = booleanPreferencesKey("mic_permission_asked")
        val LOCK_AFTER = stringPreferencesKey("lock_after")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
    }
}
