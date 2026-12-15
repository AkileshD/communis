package io.github.akileshd.communis.feature.lock.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.feature.lock.data.AppLock
import io.github.akileshd.communis.feature.lock.data.ScreenLockCheck
import io.github.akileshd.communis.feature.lock.domain.LockRules
import io.github.akileshd.communis.feature.lock.domain.LockView
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class LockUiState(
    val view: LockView,
    /** False when the phone's screen lock was removed while the lock is on (#191). */
    val hasScreenLock: Boolean = true,
    /** Changes each time the prompt should open by itself. */
    val promptRequest: Int = 0,
)

/** The gate between the open database and the app shell (DECISIONS.md #191). */
@HiltViewModel
class LockViewModel @Inject constructor(
    private val lock: AppLock,
    private val screenLock: ScreenLockCheck,
) : ViewModel() {
    private val hasScreenLock = MutableStateFlow(screenLock.hasScreenLock())

    val uiState: StateFlow<LockUiState> = combine(lock.setting, lock.memory, hasScreenLock) { setting, memory, secure ->
        LockUiState(LockRules.view(setting, memory), secure, memory.promptRequest)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        LockUiState(LockRules.view(lock.setting.value, lock.memory.value), hasScreenLock.value, lock.memory.value.promptRequest),
    )

    /** On every return to the app: the screen lock may have been removed meanwhile. */
    fun refreshScreenLock() {
        hasScreenLock.value = screenLock.hasScreenLock()
    }

    fun onPromptResult(success: Boolean) {
        if (success) lock.unlocked()
    }

    fun retry() = lock.retry()
}
