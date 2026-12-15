package io.github.akileshd.communis.feature.profile.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import io.github.akileshd.communis.core.datastore.AppPreferencesRepository
import io.github.akileshd.communis.core.datastore.LockAfter
import io.github.akileshd.communis.feature.lock.data.AppLock
import io.github.akileshd.communis.feature.lock.data.ScreenLockCheck
import io.github.akileshd.communis.feature.voice.data.MicPermission
import io.github.akileshd.communis.feature.voice.domain.MicAccess
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val loaded: Boolean = false,
    val voiceNotesEnabled: Boolean = true,
    val appLockEnabled: Boolean = false,
    val lockAfter: LockAfter = LockAfter.IMMEDIATELY,
    /** The lock can only be turned on with a phone screen lock (#183). */
    val hasScreenLock: Boolean = true,
    val lastBackupAtMillis: Long? = null,
)

/**
 * A row that exists only in debug builds (e.g. the inline-image layout mockups). Release builds
 * bind none, so nothing of a debug screen is reachable or even present there.
 */
data class DebugRow(val label: String, val intent: (Context) -> Intent)

@Module
@InstallIn(SingletonComponent::class)
abstract class DebugRowsModule {
    @Multibinds abstract fun debugRows(): Set<DebugRow>
}

/** Profile → Settings (DECISIONS.md #57, #122, #183, #184). */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val prefs: AppPreferencesRepository,
    private val permission: MicPermission,
    debugRows: Set<@JvmSuppressWildcards DebugRow>,
    private val lock: AppLock,
    private val screenLock: ScreenLockCheck,
) : ViewModel() {
    val debugRows: List<DebugRow> = debugRows.sortedBy { it.label }

    private val hasScreenLock = MutableStateFlow(screenLock.hasScreenLock())

    val uiState: StateFlow<SettingsUiState> = combine(prefs.preferences, hasScreenLock) { p, secure ->
        SettingsUiState(
            loaded = true,
            voiceNotesEnabled = p.voiceNotesEnabled,
            appLockEnabled = p.appLockEnabled,
            lockAfter = p.lockAfter,
            hasScreenLock = secure,
            lastBackupAtMillis = p.lastBackupAtMillis,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SettingsUiState())

    /** On every return to Settings: a screen lock may have been set or removed meanwhile. */
    fun refreshScreenLock() {
        hasScreenLock.value = screenLock.hasScreenLock()
    }

    /** Turning the lock on or off needs one successful prompt (#191); [success] is its result. */
    fun onAppLockPromptResult(turnOn: Boolean, success: Boolean) {
        if (!success) return
        if (turnOn && !hasScreenLock.value) return
        // The user just proved it's them: turning it on doesn't lock straight away.
        lock.unlocked()
        viewModelScope.launch { prefs.setAppLockEnabled(turnOn) }
    }

    fun setLockAfter(lockAfter: LockAfter) {
        viewModelScope.launch { prefs.setLockAfter(lockAfter) }
    }

    /** Off hides the mic everywhere and gives the permission back (API 33+, when the process ends). */
    fun setVoiceNotesEnabled(enabled: Boolean, sdkInt: Int = Build.VERSION.SDK_INT) {
        val before = uiState.value.voiceNotesEnabled
        viewModelScope.launch {
            prefs.setVoiceNotesEnabled(enabled)
            if (MicAccess.shouldRevoke(before, enabled, sdkInt) && permission.isGranted()) permission.revokeOnKill()
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
