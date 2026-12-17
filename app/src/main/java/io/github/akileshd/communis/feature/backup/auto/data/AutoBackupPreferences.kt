package io.github.akileshd.communis.feature.backup.auto.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import io.github.akileshd.communis.feature.backup.auto.domain.AutoInterval
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** What the status line says (#237, B4). [count] and [bytes] fill its blanks. */
enum class AutoStatusKind { None, Saved, Unchanged, FolderLost, KeyLost, LeftOutVoice, LeftOutPhotos, NearCeiling, Failed, TooLarge }

/** Why the last run failed, as one plain reason. */
enum class AutoFailure { FolderUnreachable, NoSpace, MissingFile, Damaged, Other }

data class AutoStatus(
    val kind: AutoStatusKind = AutoStatusKind.None,
    val atMillis: Long? = null,
    val count: Int = 0,
    val bytes: Long = 0,
    val failure: AutoFailure? = null,
)

/** Automatic backups' settings and state (#240 f). Nothing here is secret: the key id is a random label. */
data class AutoBackupSettings(
    val enabled: Boolean = false,
    val interval: AutoInterval = AutoInterval.DAILY,
    val includeVoice: Boolean = true,
    val folderUri: String? = null,
    val keyIdHex: String? = null,
    val lastSnapshotAt: Long? = null,
    val lastFingerprint: String? = null,
    val updateRunPending: Boolean = false,
    val status: AutoStatus = AutoStatus(),
)

class AutoBackupPreferences @Inject constructor(private val dataStore: DataStore<Preferences>) {
    val settings: Flow<AutoBackupSettings> = dataStore.data.map { p ->
        AutoBackupSettings(
            enabled = p[ENABLED] ?: false,
            interval = p[INTERVAL]?.let { v -> AutoInterval.entries.firstOrNull { it.name == v } } ?: AutoInterval.DAILY,
            includeVoice = p[VOICE] ?: true,
            folderUri = p[FOLDER],
            keyIdHex = p[KEY_ID],
            lastSnapshotAt = p[LAST_AT],
            lastFingerprint = p[LAST_FP],
            updateRunPending = p[UPDATE_PENDING] ?: false,
            status = AutoStatus(
                kind = p[STATUS]?.let { v -> AutoStatusKind.entries.firstOrNull { it.name == v } } ?: AutoStatusKind.None,
                atMillis = p[STATUS_AT],
                count = p[STATUS_COUNT] ?: 0,
                bytes = p[STATUS_BYTES] ?: 0,
                failure = p[STATUS_FAILURE]?.let { v -> AutoFailure.entries.firstOrNull { it.name == v } },
            ),
        )
    }.distinctUntilChanged()

    suspend fun current(): AutoBackupSettings = settings.first()

    /** Setup finished: the first snapshot is in the folder. */
    suspend fun turnOn(folderUri: String, keyIdHex: String) = dataStore.edit {
        it[ENABLED] = true
        it[FOLDER] = folderUri
        it[KEY_ID] = keyIdHex
    }

    /** Off: forgets the folder and key id; [clearState] also forgets the last run (the files were deleted). */
    suspend fun turnOff() = dataStore.edit {
        it[ENABLED] = false
        listOf(LAST_AT, STATUS_AT, STATUS_BYTES).forEach(it::remove)
        listOf(FOLDER, KEY_ID, LAST_FP, STATUS, STATUS_FAILURE).forEach(it::remove)
        it.remove(STATUS_COUNT)
    }

    suspend fun setFolder(uri: String) = dataStore.edit { it[FOLDER] = uri }

    suspend fun setKeyId(hex: String) = dataStore.edit { it[KEY_ID] = hex }

    suspend fun setInterval(interval: AutoInterval) = dataStore.edit { it[INTERVAL] = interval.name }

    suspend fun setIncludeVoice(on: Boolean) = dataStore.edit { it[VOICE] = on }

    suspend fun setUpdateRunPending(pending: Boolean) = dataStore.edit { it[UPDATE_PENDING] = pending }

    /** A snapshot was written and verified. */
    suspend fun recordSnapshot(atMillis: Long, fingerprint: String, status: AutoStatus) = dataStore.edit {
        it[LAST_AT] = atMillis
        it[LAST_FP] = fingerprint
        it[UPDATE_PENDING] = false
        write(it, status)
    }

    suspend fun setStatus(status: AutoStatus) = dataStore.edit { write(it, status) }

    /** Days (epoch day) with a clean start since the pre-update copy was made (#237). */
    suspend fun countCleanStartDay(code: Long, epochDay: Long): Int {
        var days = 0
        dataStore.edit {
            val set = if (it[PRE_UPDATE_CODE] == code) it[PRE_UPDATE_DAYS].orEmpty() else emptySet()
            val next = set + epochDay.toString()
            it[PRE_UPDATE_CODE] = code
            it[PRE_UPDATE_DAYS] = next
            days = next.size
        }
        return days
    }

    suspend fun clearCleanStartDays() = dataStore.edit {
        it.remove(PRE_UPDATE_CODE)
        it.remove(PRE_UPDATE_DAYS)
    }

    private fun write(p: androidx.datastore.preferences.core.MutablePreferences, s: AutoStatus) {
        p[STATUS] = s.kind.name
        s.atMillis?.let { p[STATUS_AT] = it } ?: p.remove(STATUS_AT)
        p[STATUS_COUNT] = s.count
        p[STATUS_BYTES] = s.bytes
        s.failure?.let { p[STATUS_FAILURE] = it.name } ?: p.remove(STATUS_FAILURE)
    }

    private companion object {
        val ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val INTERVAL = stringPreferencesKey("auto_backup_interval")
        val VOICE = booleanPreferencesKey("auto_backup_voice")
        val FOLDER = stringPreferencesKey("auto_backup_folder")
        val KEY_ID = stringPreferencesKey("auto_backup_key_id")
        val LAST_AT = longPreferencesKey("auto_backup_last_at")
        val LAST_FP = stringPreferencesKey("auto_backup_last_fingerprint")
        val UPDATE_PENDING = booleanPreferencesKey("auto_backup_update_pending")
        val STATUS = stringPreferencesKey("auto_backup_status")
        val STATUS_AT = longPreferencesKey("auto_backup_status_at")
        val STATUS_COUNT = intPreferencesKey("auto_backup_status_count")
        val STATUS_BYTES = longPreferencesKey("auto_backup_status_bytes")
        val STATUS_FAILURE = stringPreferencesKey("auto_backup_status_failure")
        val PRE_UPDATE_CODE = longPreferencesKey("pre_update_code")
        val PRE_UPDATE_DAYS = stringSetPreferencesKey("pre_update_days")
    }
}
