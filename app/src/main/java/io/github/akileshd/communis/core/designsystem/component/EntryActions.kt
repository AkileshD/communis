package io.github.akileshd.communis.core.designsystem.component

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Entry actions offered anywhere an entry is shown (DESIGN.md → Long press): the app shell
 * implements them once (sheets, undo snackbar) and provides them here, so cards and screens
 * don't depend on a feature package.
 */
@Stable
interface EntryActions {
    /** Long press: Pin, Add to folder, Delete; plus "Remove from folder" when opened inside [folderId]. */
    fun openMenu(entryId: String, folderId: String? = null)

    /** Straight to the folder picker. */
    fun addToFolder(entryId: String)

    /** Delete now, with an undo snackbar (DECISIONS.md #94). */
    fun delete(entryId: String, title: String?)
}

/** No-op actions for previews and tests. */
object NoEntryActions : EntryActions {
    override fun openMenu(entryId: String, folderId: String?) = Unit
    override fun addToFolder(entryId: String) = Unit
    override fun delete(entryId: String, title: String?) = Unit
}

val LocalEntryActions = staticCompositionLocalOf<EntryActions> { NoEntryActions }

/** The folder a list is showing, so long-press can offer "Remove from …". */
val LocalFolderContext = staticCompositionLocalOf<String?> { null }
