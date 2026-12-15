package io.github.akileshd.communis.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** The opt-in update check's state (ARCHITECTURE.md → Updates, DECISIONS.md #202–#208). Nothing here is sensitive. */
data class UpdatePreferences(
    /** Off until the user says yes (#202). */
    val checkEnabled: Boolean = false,
    /** The one-time question has been answered, either way (#207). */
    val questionAnswered: Boolean = false,
    /** Cold starts that reached the journal, for "second launch" (#207). */
    val launchCount: Int = 0,
    /** Wall-clock millis of the last attempt, failed or not: it starts the next 24 h (#206). */
    val lastCheckAtMillis: Long? = null,
    /** Wall-clock millis of the last check that got an answer. */
    val lastSuccessAtMillis: Long? = null,
    /** The newest version GitHub reported that is newer than the installed one, as "1.1.0". */
    val latestKnownVersion: String? = null,
    /** The version the update prompt was dismissed for (Later); asked again only for a newer one (#208). */
    val dismissedVersion: String? = null,
    /** The versionCode whose What's new was shown (or recorded on a fresh install), #208. */
    val lastSeenVersionCode: Long? = null,
)

class UpdatePreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val preferences: Flow<UpdatePreferences> = dataStore.data
        .map { p ->
            UpdatePreferences(
                checkEnabled = p[CHECK_ENABLED] ?: false,
                questionAnswered = p[QUESTION_ANSWERED] ?: false,
                launchCount = p[LAUNCH_COUNT] ?: 0,
                lastCheckAtMillis = p[LAST_CHECK_AT],
                lastSuccessAtMillis = p[LAST_SUCCESS_AT],
                latestKnownVersion = p[LATEST_KNOWN],
                dismissedVersion = p[DISMISSED],
                lastSeenVersionCode = p[LAST_SEEN_CODE],
            )
        }
        .distinctUntilChanged()

    suspend fun current(): UpdatePreferences = preferences.first()

    suspend fun setCheckEnabled(enabled: Boolean) {
        dataStore.edit { it[CHECK_ENABLED] = enabled }
    }

    /** Check daily → on; Not now (or swiping the sheet away) → off. Either way never asked again (#207). */
    suspend fun answerQuestion(checkDaily: Boolean) {
        dataStore.edit {
            it[QUESTION_ANSWERED] = true
            it[CHECK_ENABLED] = checkDaily
        }
    }

    suspend fun countLaunch() {
        dataStore.edit { it[LAUNCH_COUNT] = ((it[LAUNCH_COUNT] ?: 0) + 1).coerceAtMost(LAUNCH_COUNT_CAP) }
    }

    suspend fun recordAttempt(atMillis: Long) {
        dataStore.edit { it[LAST_CHECK_AT] = atMillis }
    }

    suspend fun recordSuccess(atMillis: Long, newerVersion: String?) {
        dataStore.edit {
            it[LAST_SUCCESS_AT] = atMillis
            if (newerVersion != null) it[LATEST_KNOWN] = newerVersion
        }
    }

    suspend fun dismiss(version: String) {
        dataStore.edit { it[DISMISSED] = version }
    }

    suspend fun setLastSeenVersionCode(code: Long) {
        dataStore.edit { it[LAST_SEEN_CODE] = code }
    }

    /** A fresh install has no stored code: record this one, so What's new waits for the next update (#208). */
    suspend fun initLastSeenVersionCode(code: Long) {
        dataStore.edit { if (it[LAST_SEEN_CODE] == null) it[LAST_SEEN_CODE] = code }
    }

    private companion object {
        // Keys are persisted: never rename.
        val CHECK_ENABLED = booleanPreferencesKey("update_check_enabled")
        val QUESTION_ANSWERED = booleanPreferencesKey("update_question_answered")
        val LAUNCH_COUNT = intPreferencesKey("launch_count")
        val LAST_CHECK_AT = longPreferencesKey("last_update_check_at")
        val LAST_SUCCESS_AT = longPreferencesKey("last_update_success_at")
        val LATEST_KNOWN = stringPreferencesKey("latest_known_version")
        val DISMISSED = stringPreferencesKey("dismissed_update_version")
        val LAST_SEEN_CODE = longPreferencesKey("last_seen_version_code")

        /** Only "first" and "second or later" matter; the cap keeps the number meaningless beyond that. */
        const val LAUNCH_COUNT_CAP = 100
    }
}
