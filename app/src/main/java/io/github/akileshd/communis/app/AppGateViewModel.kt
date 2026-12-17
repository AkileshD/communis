package io.github.akileshd.communis.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.common.ApplicationScope
import io.github.akileshd.communis.core.database.DatabaseOpenResult
import io.github.akileshd.communis.core.database.DatabaseOpener
import io.github.akileshd.communis.core.storage.OrphanImageSweeper
import io.github.akileshd.communis.feature.backup.data.BackupService
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Opens the encrypted database before any screen touches it. State null = still opening. */
@HiltViewModel
class AppGateViewModel @Inject constructor(
    private val opener: DatabaseOpener,
    private val sweeper: OrphanImageSweeper,
    private val backup: BackupService,
    private val autoBackups: io.github.akileshd.communis.feature.backup.auto.data.AutoBackupRunner,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val _state = MutableStateFlow<DatabaseOpenResult?>(null)
    val state: StateFlow<DatabaseOpenResult?> = _state.asStateFlow()

    init {
        // A backup import never outlives its process (#198 b), whatever the database's state.
        appScope.launch { backup.clearLeftovers() }
        retry()
    }

    fun retry() {
        _state.value = null
        viewModelScope.launch {
            val result = opener.open()
            _state.value = result
            autoBackups.journalReady = result == DatabaseOpenResult.Ready
            // Best effort, off the UI path; a failure is retried on the next start (#99).
            if (result == DatabaseOpenResult.Ready) appScope.launch { sweeper.sweep() }
        }
    }
}
