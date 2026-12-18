package io.github.akileshd.communis.feature.backup.auto.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.common.IoDispatcher
import io.github.akileshd.communis.feature.backup.auto.data.AutoBackupPreferences
import io.github.akileshd.communis.feature.backup.auto.data.AutoBackupRunner
import io.github.akileshd.communis.feature.backup.auto.data.AutoProgress
import io.github.akileshd.communis.feature.backup.auto.data.AutoResult
import io.github.akileshd.communis.feature.backup.auto.data.AutoStatus
import io.github.akileshd.communis.feature.backup.auto.data.AutoStatusKind
import io.github.akileshd.communis.feature.backup.auto.data.BackupFolder
import io.github.akileshd.communis.feature.backup.auto.data.BackupFolders
import io.github.akileshd.communis.feature.backup.auto.data.PreparedRestore
import io.github.akileshd.communis.feature.backup.auto.data.RestoreCommit
import io.github.akileshd.communis.feature.backup.auto.domain.AutoFormatException
import io.github.akileshd.communis.feature.backup.auto.domain.AutoInterval
import io.github.akileshd.communis.feature.backup.auto.domain.AutoKeys
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ── Settings rows ──────────────────────────────────────────────────────────────────────────

data class AutoSettingsUi(
    val loaded: Boolean = false,
    val enabled: Boolean = false,
    val interval: AutoInterval = AutoInterval.DAILY,
    val includeVoice: Boolean = true,
    val folderName: String? = null,
    val status: AutoStatus = AutoStatus(),
    val progress: AutoProgress? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AutoBackupSettingsViewModel @Inject constructor(
    private val prefs: AutoBackupPreferences,
    private val runner: AutoBackupRunner,
    private val folders: BackupFolders,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {
    private val refresh = MutableStateFlow(0)

    val uiState: StateFlow<AutoSettingsUi> = combine(prefs.settings, runner.progress, refresh) { s, p, _ -> s to p }
        .mapLatest { (s, p) ->
            withContext(io) {
                val uri = s.folderUri
                // A grant revoked in system settings shows as paused at once, not only after the next run.
                val lost = s.enabled && (uri == null || !folders.hasGrant(uri))
                AutoSettingsUi(
                    loaded = true,
                    enabled = s.enabled,
                    interval = s.interval,
                    includeVoice = s.includeVoice,
                    folderName = uri?.let(folders::displayName),
                    status = if (lost) AutoStatus(AutoStatusKind.FolderLost) else s.status,
                    progress = p,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), AutoSettingsUi())

    /** Settings came back to the front: the grant may have changed meanwhile. */
    fun refresh() = refresh.update { it + 1 }

    fun setInterval(interval: AutoInterval) = viewModelScope.launch { runner.setInterval(interval) }

    fun setIncludeVoice(on: Boolean) = viewModelScope.launch { runner.setIncludeVoice(on) }

    fun backUpNow() = viewModelScope.launch { runner.backUpNow() }

    fun pickFolderAgain(uri: String) = viewModelScope.launch {
        runner.pickFolderAgain(uri)
        refresh()
    }

    fun turnOff(deleteFiles: Boolean) = viewModelScope.launch { runner.turnOff(deleteFiles) }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
    }
}

// ── Turning on, Start over, Check, Resume ─────────────────────────────────────────────────

enum class AutoFlowMode { Setup, StartOver, Check, Resume }

sealed interface AutoFlowStep {
    data object Explain : AutoFlowStep
    data object Password : AutoFlowStep
    data class Working(val progress: AutoProgress?) : AutoFlowStep
    data object Done : AutoFlowStep
    data object TooLarge : AutoFlowStep
    data object Failed : AutoFlowStep
    data object FolderRefused : AutoFlowStep

    /** Check and Resume: true right, false wrong, null the folder couldn't be reached. */
    data class Checked(val right: Boolean?) : AutoFlowStep
}

data class AutoFlowUi(val mode: AutoFlowMode, val step: AutoFlowStep)

@HiltViewModel
class AutoBackupFlowViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val runner: AutoBackupRunner,
) : ViewModel() {
    val mode: AutoFlowMode = savedStateHandle.get<String>(ARG_MODE)?.let { m -> AutoFlowMode.entries.firstOrNull { it.name == m } } ?: AutoFlowMode.Setup
    private var folderUri: String? = savedStateHandle[KEY_FOLDER]
    private val handle = savedStateHandle
    private val _state = MutableStateFlow(AutoFlowUi(mode, if (mode == AutoFlowMode.Setup && folderUri == null) AutoFlowStep.Explain else AutoFlowStep.Password))
    val uiState: StateFlow<AutoFlowUi> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            runner.progress.collect { p -> _state.update { s -> if (s.step is AutoFlowStep.Working) s.copy(step = AutoFlowStep.Working(p)) else s } }
        }
    }

    fun onFolderPicked(uri: String) {
        folderUri = uri
        handle[KEY_FOLDER] = uri
        set(AutoFlowStep.Password)
    }

    /** The password from the field; cleared by the runner after the KDF. */
    fun submit(password: CharArray) {
        set(AutoFlowStep.Working(null))
        viewModelScope.launch {
            set(
                when (mode) {
                    AutoFlowMode.Setup -> {
                        val uri = folderUri
                        if (uri == null) {
                            password.fill('\u0000')
                            AutoFlowStep.Explain
                        } else {
                            outcome(runner.setUp(uri, password))
                        }
                    }
                    AutoFlowMode.StartOver -> outcome(runner.startOver(password))
                    AutoFlowMode.Check -> AutoFlowStep.Checked(runner.checkPassword(password))
                    AutoFlowMode.Resume -> runner.resume(password).let { if (it == true) AutoFlowStep.Done else AutoFlowStep.Checked(it) }
                },
            )
        }
    }

    fun again() = set(AutoFlowStep.Password)

    private fun outcome(r: AutoResult): AutoFlowStep = when (r) {
        is AutoResult.Saved -> AutoFlowStep.Done
        AutoResult.TooLarge -> AutoFlowStep.TooLarge
        AutoResult.FolderLost -> AutoFlowStep.FolderRefused
        else -> AutoFlowStep.Failed
    }

    private fun set(step: AutoFlowStep) = _state.update { it.copy(step = step) }

    companion object {
        const val ARG_MODE = "mode"
        private const val KEY_FOLDER = "folder"
    }
}

// ── Restore (#239) ────────────────────────────────────────────────────────────────────────

data class SnapshotRow(val name: String, val createdAt: Long?, val beforeRestore: Boolean, val entries: Int, val photos: Int, val voiceNotes: Int, val openable: Boolean)

sealed interface AutoRestoreStep {
    data object Opening : AutoRestoreStep
    data class NeedFolder(val empty: Boolean = false) : AutoRestoreStep
    data class NeedPassword(val wrong: Boolean = false) : AutoRestoreStep
    data class Choose(val rows: List<SnapshotRow>) : AutoRestoreStep
    data class Confirm(val row: SnapshotRow, val safetyCopy: Boolean) : AutoRestoreStep
    data class Working(val progress: AutoProgress?) : AutoRestoreStep
    data class SafetyFailed(val row: SnapshotRow) : AutoRestoreStep
    data object Damaged : AutoRestoreStep
    data class Done(val entries: Int, val createdAt: Long, val leftOut: Int) : AutoRestoreStep
    data object Failed : AutoRestoreStep
    data object NotMoved : AutoRestoreStep
}

@HiltViewModel
class AutoRestoreViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val runner: AutoBackupRunner,
    private val prefs: AutoBackupPreferences,
) : ViewModel() {
    /** From the route, or set by the key-loss screen, which shows this flow outside navigation. */
    var keyLoss: Boolean = savedStateHandle.get<Boolean>(ARG_KEY_LOSS) ?: false
    private val _state = MutableStateFlow<AutoRestoreStep>(AutoRestoreStep.Opening)
    val uiState: StateFlow<AutoRestoreStep> = _state.asStateFlow()
    private var folder: BackupFolder? = null
    private var keys: AutoKeys? = null
    private var prepared: PreparedRestore? = null
    private var job: Job? = null

    init {
        viewModelScope.launch {
            runner.progress.collect { p -> _state.update { s -> if (s is AutoRestoreStep.Working) AutoRestoreStep.Working(p) else s } }
        }
        // The folder in use when there is one (DataStore and the grant outlive a lost journal key), else ask.
        viewModelScope.launch { open(null, usePrefs = true) }
    }

    fun onFolderPicked(uri: String) = viewModelScope.launch { open(uri, usePrefs = false) }

    private suspend fun open(uri: String?, usePrefs: Boolean) {
        _state.value = AutoRestoreStep.Opening
        val f = if (uri != null || (usePrefs && prefs.current().folderUri != null)) runner.restoreFolder(uri) else null
        if (f == null) {
            _state.value = AutoRestoreStep.NeedFolder(empty = uri != null)
            return
        }
        folder = f
        val k = runner.deviceKeys(f)
        if (k == null) _state.value = AutoRestoreStep.NeedPassword() else showList(k)
    }

    fun submitPassword(password: CharArray) {
        val f = folder ?: return
        _state.value = AutoRestoreStep.Opening
        viewModelScope.launch {
            try {
                showList(runner.passwordKeys(f, password))
            } catch (e: AutoFormatException.WrongPassword) {
                _state.value = AutoRestoreStep.NeedPassword(wrong = true)
            } catch (e: AutoFormatException.NotOurs) {
                _state.value = AutoRestoreStep.NeedFolder(empty = true)
            } catch (e: java.io.IOException) {
                _state.value = AutoRestoreStep.NeedFolder(empty = true)
            }
        }
    }

    private suspend fun showList(k: AutoKeys) {
        keys?.wipe()
        keys = k
        val f = folder ?: return
        val rows = runner.list(f, k).map { s ->
            SnapshotRow(s.name, s.manifest?.createdAt, s.beforeRestore, s.manifest?.counts?.entries ?: 0, s.photos, s.voiceNotes, s.openable)
        }
        _state.value = if (rows.isEmpty()) AutoRestoreStep.NeedFolder(empty = true) else AutoRestoreStep.Choose(rows)
    }

    fun choose(row: SnapshotRow) {
        if (!row.openable) return
        viewModelScope.launch {
            val copy = !keyLoss && prefs.current().enabled
            _state.value = AutoRestoreStep.Confirm(row, copy)
        }
    }

    fun back() {
        val f = folder
        val k = keys
        if (f != null && k != null) viewModelScope.launch { showList(k) } else _state.value = AutoRestoreStep.NeedFolder()
    }

    /** Validate everything, then the safety copy, then the commit (#239). [skipCopy]: the second confirmation was given. */
    fun restore(row: SnapshotRow, skipCopy: Boolean = false) {
        val f = folder ?: return
        val k = keys ?: return
        _state.value = AutoRestoreStep.Working(null)
        job = viewModelScope.launch {
            val p = prepared?.takeIf { it.name == row.name } ?: try {
                runner.prepare(f, k, row.name, keyLoss).also { prepared = it }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = AutoRestoreStep.Damaged
                return@launch
            }
            if (!keyLoss && !skipCopy && !runner.safetyCopy()) {
                _state.value = AutoRestoreStep.SafetyFailed(row)
                return@launch
            }
            _state.value = when (val r = runner.commit(p, keyLoss)) {
                is RestoreCommit.Restored -> AutoRestoreStep.Done(r.entries, r.createdAt, r.leftOut)
                RestoreCommit.Failed -> AutoRestoreStep.Failed
                RestoreCommit.NotMoved -> AutoRestoreStep.NotMoved
            }
            prepared = null
        }
    }

    /** Cancel while checking (before the commit). */
    fun cancel() {
        job?.cancel()
        viewModelScope.launch {
            runner.discard()
            prepared = null
            back()
        }
    }

    /** A checked snapshot left in `backup-import/` is deleted on the next start (#198 b). */
    override fun onCleared() {
        keys?.wipe()
    }

    companion object {
        const val ARG_KEY_LOSS = "keyLoss"
    }
}
