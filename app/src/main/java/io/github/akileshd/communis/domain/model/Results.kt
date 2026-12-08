package io.github.akileshd.communis.domain.model

sealed interface UpdateEntryResult {
    /** [orphanedImageIds]: image refs removed because nothing references them any more; their files must be deleted. */
    data class Updated(val entry: Entry, val orphanedImageIds: List<String>) : UpdateEntryResult
    data object NotFound : UpdateEntryResult
}

sealed interface DeleteEntryResult {
    /** [orphanedImageIds]: image refs removed because nothing references them any more; their files must be deleted. */
    data class Deleted(val orphanedImageIds: List<String>) : DeleteEntryResult
    data object NotFound : DeleteEntryResult
}

sealed interface FolderNameResult {
    data class Success(val folder: Folder) : FolderNameResult
    data object BlankName : FolderNameResult
    data object TooLong : FolderNameResult

    /** Another folder already has this name (ignoring case). */
    data object DuplicateName : FolderNameResult
    data object NotFound : FolderNameResult
}

sealed interface FolderMembershipResult {
    data object Success : FolderMembershipResult
    data object EntryNotFound : FolderMembershipResult
    data object FolderNotFound : FolderMembershipResult
}
