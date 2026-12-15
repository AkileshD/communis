package io.github.akileshd.communis.feature.updates.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.datastore.UpdatePreferencesRepository
import io.github.akileshd.communis.core.network.update.ReleaseVersion
import io.github.akileshd.communis.core.network.update.UpdateCheckResult
import io.github.akileshd.communis.feature.updates.data.InstalledVersion
import io.github.akileshd.communis.feature.updates.data.UpdateCoordinator
import io.github.akileshd.communis.feature.updates.domain.UpdateStatus
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Settings → Updates (DECISIONS.md #208). */
@Immutable
data class UpdateSettingsUi(
    val loaded: Boolean = false,
    val dailyCheck: Boolean = false,
    val checking: Boolean = false,
    val version: String = "",
    val status: UpdateStatus = UpdateStatus.NeverChecked,
    /** The last Check now got no answer: "Couldn't reach GitHub. Try again later." */
    val checkNowFailed: Boolean = false,
)

@HiltViewModel
class UpdateSettingsViewModel @Inject constructor(
    private val prefs: UpdatePreferencesRepository,
    private val coordinator: UpdateCoordinator,
    private val installed: InstalledVersion,
) : ViewModel() {
    private val checkNowFailed = MutableStateFlow(false)

    val uiState: StateFlow<UpdateSettingsUi> = combine(prefs.preferences, coordinator.checking, checkNowFailed) { p, checking, failed ->
        UpdateSettingsUi(
            loaded = true,
            dailyCheck = p.checkEnabled,
            checking = checking,
            version = installed.name,
            status = UpdateStatus.of(installed.release, p.latestKnownVersion?.let(ReleaseVersion::parse), p.lastCheckAtMillis, p.lastSuccessAtMillis),
            checkNowFailed = failed && !checking,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UpdateSettingsUi())

    /** The switch also answers the one-time question, so it is never asked after a choice here (#207). */
    fun setDailyCheck(enabled: Boolean) {
        viewModelScope.launch {
            prefs.answerQuestion(checkDaily = enabled)
            if (enabled) coordinator.checkIfDue()
        }
    }

    fun checkNow() {
        checkNowFailed.value = false
        viewModelScope.launch { checkNowFailed.value = coordinator.checkNow() is UpdateCheckResult.Failed }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
