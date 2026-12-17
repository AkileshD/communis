package io.github.akileshd.communis.feature.folders.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.domain.model.FolderNameResult
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.repository.FolderRepository
import io.github.akileshd.communis.domain.text.EntryText
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import io.github.akileshd.communis.domain.repository.DiaryRepository
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which sheet is open for the target entry. */
enum class OrganiseSheet { None, Actions, Folders, Diaries }

/** A diary the long-press sheet offers (#233): visible ones, and the entry's own if hidden. */
@Immutable
data class DiaryPick(val id: String, val name: String, val hidden: Boolean = false)

@Immutable
data class FolderChoice(val id: String, val name: String, val checked: Boolean, val builtIn: Boolean = false)

@Immutable
data class OrganiseUiState(
    val sheet: OrganiseSheet = OrganiseSheet.None,
    val entryId: String? = null,
    /** Display title (title, else first line), null for "Untitled". */
    val title: String? = null,
    val pinned: Boolean = false,
    /** Folder the long press came from, for "Remove from …"; with its name. */
    val contextFolderId: String? = null,
    val contextFolderName: String? = null,
    val folders: List<FolderChoice> = emptyList(),
    /** The entry's diary (#233) and the ones it can move to. */
    val diaryId: String? = null,
    val diaries: List<DiaryPick> = emptyList(),
)

/** Errors for the folder name dialog. */
enum class FolderNameError { Blank, TooLong, Duplicate, BuiltIn }

/**
 * Long-press actions and the folder picker (DESIGN.md → Long press, DECISIONS.md #98), hosted once
 * by the app shell. Pin/unpin, add to / remove from folders (an entry can be in several), create a
 * folder on the spot, delete with undo.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OrganiseViewModel @Inject constructor(
    private val entries: EntryRepository,
    private val folders: FolderRepository,
    private val deletion: EntryDeletion,
    private val diaries: DiaryRepository,
) : ViewModel() {
    private data class Target(val sheet: OrganiseSheet, val entryId: String, val folderId: String?)

    private val target = MutableStateFlow<Target?>(null)

    val uiState: StateFlow<OrganiseUiState> = target.flatMapLatest { t ->
        if (t == null || t.sheet == OrganiseSheet.None) {
            flowOf(OrganiseUiState())
        } else {
            combine(
                entries.observeEntry(t.entryId),
                folders.observeFolders(),
                folders.observeFolderIdsForEntry(t.entryId),
                diaries.diaries(),
            ) { entry, all, memberOf, diaryList ->
                if (entry == null) {
                    OrganiseUiState()
                } else {
                    OrganiseUiState(
                        sheet = t.sheet,
                        entryId = entry.id,
                        title = EntryText.displayTitle(entry.title, entry.bodyPlain),
                        pinned = entry.pinned,
                        contextFolderId = t.folderId?.takeIf { it in memberOf },
                        contextFolderName = all.firstOrNull { it.id == t.folderId }?.name,
                        folders = all.map { FolderChoice(it.id, it.name, it.id in memberOf, builtIn = it.builtIn != null) },
                        diaryId = entry.details.diaryId,
                        diaries = diaryList.filter { !it.hidden || it.id == entry.details.diaryId }.map { DiaryPick(it.id, it.name, it.hidden) },
                    )
                }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), OrganiseUiState())

    /** Undo snackbar source and delete failures (shown by the shell). */
    val lastDeletion: StateFlow<EntryDeletion.Request?> = deletion.lastRequest
    val deletionFailure: StateFlow<EntryDeletion.Failure?> = deletion.failure

    fun openMenu(entryId: String, folderId: String?) {
        target.value = Target(OrganiseSheet.Actions, entryId, folderId)
    }

    fun openFolders(entryId: String) {
        target.value = Target(OrganiseSheet.Folders, entryId, null)
    }

    fun showFolders() {
        target.update { it?.copy(sheet = OrganiseSheet.Folders) }
    }

    fun showDiaries() {
        target.update { it?.copy(sheet = OrganiseSheet.Diaries) }
    }

    /** Add to / change / take out of a diary (#233, #240 e): one entry, then the sheet closes. */
    fun setDiary(diaryId: String?) {
        val id = uiState.value.entryId ?: return
        viewModelScope.launch { diaries.setDiary(id, diaryId) }
        close()
    }

    fun close() {
        target.value = null
    }

    fun togglePin() {
        val s = uiState.value
        val id = s.entryId ?: return
        viewModelScope.launch { entries.setPinned(id, !s.pinned) }
        close()
    }

    fun toggleFolder(folderId: String) {
        val s = uiState.value
        val id = s.entryId ?: return
        val inFolder = s.folders.firstOrNull { it.id == folderId }?.checked ?: return
        viewModelScope.launch {
            if (inFolder) folders.removeEntry(id, folderId) else folders.addEntry(id, folderId)
        }
    }

    fun removeFromContextFolder() {
        val s = uiState.value
        val id = s.entryId ?: return
        val folderId = s.contextFolderId ?: return
        viewModelScope.launch { folders.removeEntry(id, folderId) }
        close()
    }

    /** Creates a folder and puts the target entry in it. Returns an error for the dialog, or null on success. */
    suspend fun createFolderWithEntry(name: String): FolderNameError? {
        val id = uiState.value.entryId
        val r = folders.create(name)
        if (r is FolderNameResult.Success && id != null) folders.addEntry(id, r.folder.id)
        return r.toError()
    }

    fun delete() {
        val s = uiState.value
        val id = s.entryId ?: return
        deletion.request(id, s.title)
        close()
    }

    fun delete(entryId: String, title: String?) = deletion.request(entryId, title)

    fun undoDelete(entryId: String) = deletion.undo(entryId)

    fun dismissUndo(entryId: String) = deletion.dismiss(entryId)

    fun deleteNow(entryId: String) = deletion.deleteNow(entryId)

    fun clearFailure() = deletion.clearFailure()

    private companion object {
        const val STOP_MS = 5_000L
    }
}

internal fun FolderNameResult.toError(): FolderNameError? = when (this) {
    is FolderNameResult.Success -> null
    FolderNameResult.BlankName -> FolderNameError.Blank
    FolderNameResult.TooLong -> FolderNameError.TooLong
    FolderNameResult.DuplicateName -> FolderNameError.Duplicate
    FolderNameResult.NotFound -> FolderNameError.Blank
    FolderNameResult.BuiltIn -> FolderNameError.BuiltIn
}
