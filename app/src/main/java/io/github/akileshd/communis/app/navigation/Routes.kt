package io.github.akileshd.communis.app.navigation

import kotlinx.serialization.Serializable

// Type-safe Navigation Compose routes (DECISIONS.md #26). Property names are read back from
// SavedStateHandle by the ViewModels (EditorViewModel.ARG_*, EntryViewModel.ARG_ENTRY_ID).

@Serializable
data object HomeRoute

@Serializable
data object SearchRoute

@Serializable
data object ArchiveRoute

@Serializable
data object ProfileRoute

/**
 * [letter]: a new letter to later (#160).
 * New entry (all null), edit [entryId], or resume draft [draftId]. [shareKey]: a new entry for a
 * shared image waiting in PendingShareHolder under that key (in memory only; never a path).
 */
@Serializable
data class EditorRoute(val entryId: String? = null, val draftId: String? = null, val shareKey: String? = null, val letter: Boolean = false)

@Serializable
data class EntryRoute(val entryId: String)

/** The entry's highlight, full screen (#144); property name matches EntryViewModel.ARG_ENTRY_ID. */
@Serializable
data class QuoteCardRoute(val entryId: String)

/** Archive → Looking back (#156). */
@Serializable
data object YearInCoversRoute

@Serializable
data object MemoryRoute

@Serializable
data object ThenAndNowRoute

/** "See all" from Home. */
@Serializable
data object AllEntriesRoute

/** One folder from Archive; property name matches FolderViewModel.ARG_FOLDER_ID. */
@Serializable
data class FolderRoute(val folderId: String)

/** Archive, Home or an entry → the Diary (#234); [diaryId] opens that tab. Matches DiaryViewModel.ARG_DIARY_ID. */
@Serializable
data class DiaryRoute(val diaryId: String? = null)

/** Settings → Back up now (#192). */
@Serializable
data object BackupRoute

/** Settings → Restore from a backup (#194). */
@Serializable
data object RestoreRoute

/** Automatic backups: turning on, Start over, Check my password, going on after key loss (#236). */
@Serializable
data class AutoBackupFlowRoute(val mode: String)

/** Restore from automatic backups (#239). */
@Serializable
data class AutoRestoreRoute(val keyLoss: Boolean = false)

/** Settings → About communis (#209). */
@Serializable
data object AboutRoute

/** About → Open-source licences (#209). */
@Serializable
data object LicencesRoute
