package io.github.akileshd.communis.feature.backup.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.feature.backup.data.BackupService
import io.github.akileshd.communis.feature.backup.data.ExportResult
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface BackupPhase {
    data object Form : BackupPhase
    data class Running(val done: Int, val total: Int) : BackupPhase
    data class Done(val name: String?) : BackupPhase
    data class Cancelled(val removed: Boolean) : BackupPhase
    data class Failed(val removed: Boolean) : BackupPhase
}

data class BackupUiState(val phase: BackupPhase = BackupPhase.Form, val suggestedName: String = "")

/** Back up screen (#192). Holds the password only as the [start] call's CharArray, cleared after. */
@HiltViewModel
class BackupViewModel @Inject constructor(private val service: BackupService) : ViewModel() {
    private val _uiState = MutableStateFlow(BackupUiState(suggestedName = service.suggestedName()))
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()
    private val cancelled = AtomicBoolean(false)

    fun start(uri: String, password: CharArray) {
        if (_uiState.value.phase is BackupPhase.Running) {
            password.fill(0.toChar())
            return
        }
        cancelled.set(false)
        _uiState.update { it.copy(phase = BackupPhase.Running(0, 0)) }
        viewModelScope.launch {
            val result = try {
                service.export(uri, password, cancelled::get) { done, total ->
                    _uiState.update { s -> if (s.phase is BackupPhase.Running) s.copy(phase = BackupPhase.Running(done, total)) else s }
                }
            } finally {
                password.fill(0.toChar())
            }
            _uiState.update {
                it.copy(
                    phase = when (result) {
                        is ExportResult.Done -> BackupPhase.Done(result.name)
                        is ExportResult.Cancelled -> BackupPhase.Cancelled(result.removed)
                        is ExportResult.Failed -> BackupPhase.Failed(result.removed)
                    },
                )
            }
        }
    }

    fun cancel() = cancelled.set(true)

    /** The save screen made a document but the password was gone (process death): remove it. */
    fun discard(uri: String) {
        viewModelScope.launch { service.deleteDocumentAsync(uri) }
    }
}
