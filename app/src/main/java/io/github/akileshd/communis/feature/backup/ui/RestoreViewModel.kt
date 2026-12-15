package io.github.akileshd.communis.feature.backup.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.common.ApplicationScope
import io.github.akileshd.communis.feature.backup.data.BackupService
import io.github.akileshd.communis.feature.backup.data.CommitResult
import io.github.akileshd.communis.feature.backup.data.ImportProblem
import io.github.akileshd.communis.feature.backup.data.OpenResult
import io.github.akileshd.communis.feature.backup.data.PreparedImport
import io.github.akileshd.communis.feature.backup.domain.MergeSummary
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Why the restore stopped: the import's problems plus the two commit failures. */
enum class RestoreError { WrongPassword, Damaged, TooLarge, NotABackup, Newer, NoSpace, Unreadable, AddFailed, NotMoved }

sealed interface RestorePhase {
    data object Pick : RestorePhase
    data class Password(val uri: String, val name: String?) : RestorePhase
    data class Checking(val done: Int, val total: Int) : RestorePhase
    data class Summary(val summary: MergeSummary) : RestorePhase
    data object Adding : RestorePhase
    data class Added(val summary: MergeSummary) : RestorePhase

    /** [retry]: where Try again goes; null when only Done makes sense. */
    data class Error(val error: RestoreError, val retry: RestorePhase?) : RestorePhase
}

/**
 * Restore screen (#194, #195). Nothing changes in the journal before Add. The prepared import (its
 * files in `backup-import/`) lives here, not in the UI state; leaving the screen throws it away.
 */
@HiltViewModel
class RestoreViewModel @Inject constructor(
    private val service: BackupService,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val _phase = MutableStateFlow<RestorePhase>(RestorePhase.Pick)
    val phase: StateFlow<RestorePhase> = _phase.asStateFlow()
    private var prepared: PreparedImport? = null
    private var checking: Job? = null

    fun picked(uri: String) {
        _phase.value = RestorePhase.Password(uri, service.displayName(uri))
    }

    fun open(password: CharArray, keyLoss: Boolean) {
        val from = _phase.value as? RestorePhase.Password ?: run {
            password.fill(0.toChar())
            return
        }
        _phase.value = RestorePhase.Checking(0, 0)
        checking = viewModelScope.launch {
            val result = try {
                service.open(from.uri, password, keyLoss) { done, total ->
                    if (_phase.value is RestorePhase.Checking) _phase.value = RestorePhase.Checking(done, total)
                }
            } finally {
                password.fill(0.toChar())
            }
            _phase.value = when (result) {
                is OpenResult.Ready -> {
                    prepared = result.prepared
                    RestorePhase.Summary(result.prepared.summary)
                }
                is OpenResult.Refused -> RestorePhase.Error(result.problem.toError(), retryFor(result.problem, from))
            }
        }
    }

    /** Back while checking: stop, and start again from choosing the file. */
    fun stopChecking() {
        val job = checking ?: return
        if (_phase.value !is RestorePhase.Checking) return
        job.cancel()
        checking = null
        _phase.value = RestorePhase.Pick
    }

    fun add(keyLoss: Boolean) {
        val p = prepared ?: return
        if (_phase.value !is RestorePhase.Summary) return
        prepared = null
        _phase.value = RestorePhase.Adding
        // The commit must finish even if the screen goes away: run it outside the ViewModel's scope.
        appScope.launch {
            val result = if (keyLoss) service.restoreAfterKeyLoss(p) else service.commit(p)
            _phase.value = when (result) {
                is CommitResult.Added -> RestorePhase.Added(result.summary)
                CommitResult.Failed -> RestorePhase.Error(RestoreError.AddFailed, null)
                CommitResult.NotMoved -> RestorePhase.Error(RestoreError.NotMoved, null)
            }
        }
    }

    fun retry(to: RestorePhase) {
        _phase.value = to
    }

    /** Cancel on the summary: drop the checked files and start over. */
    fun cancelSummary() {
        discard()
        _phase.value = RestorePhase.Pick
    }

    private fun discard() {
        if (prepared == null) return
        prepared = null
        appScope.launch { service.discard() }
    }

    override fun onCleared() {
        discard()
    }

    private fun retryFor(problem: ImportProblem, from: RestorePhase.Password): RestorePhase? = when (problem) {
        ImportProblem.WrongPassword -> from
        ImportProblem.Newer, ImportProblem.NoSpace -> null
        else -> RestorePhase.Pick
    }

    private fun ImportProblem.toError(): RestoreError = when (this) {
        ImportProblem.WrongPassword -> RestoreError.WrongPassword
        ImportProblem.Damaged -> RestoreError.Damaged
        ImportProblem.TooLarge -> RestoreError.TooLarge
        ImportProblem.NotABackup -> RestoreError.NotABackup
        ImportProblem.Newer -> RestoreError.Newer
        ImportProblem.NoSpace -> RestoreError.NoSpace
        ImportProblem.Unreadable -> RestoreError.Unreadable
    }
}
