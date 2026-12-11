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
import io.github.akileshd.communis.feature.voice.data.MicPermission
import io.github.akileshd.communis.feature.voice.domain.MicAccess
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(val loaded: Boolean = false, val voiceNotesEnabled: Boolean = true)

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

/** Profile → Settings (DECISIONS.md #57, #122). */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val prefs: AppPreferencesRepository,
    private val permission: MicPermission,
    debugRows: Set<@JvmSuppressWildcards DebugRow>,
) : ViewModel() {
    val debugRows: List<DebugRow> = debugRows.sortedBy { it.label }

    val uiState: StateFlow<SettingsUiState> = prefs.preferences
        .map { SettingsUiState(loaded = true, voiceNotesEnabled = it.voiceNotesEnabled) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SettingsUiState())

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
