package io.github.akileshd.communis.domain.model

sealed interface UpdateEntryResult {
    /** [orphanedImageIds]: image refs removed because nothing references them any more; their files must be deleted. */
    data class Updated(
        val entry: Entry,
        val orphanedImageIds: List<String>,
        /** Voice notes removed from the body that nothing else uses: refs already deleted; delete the files. */
        val orphanedAudioIds: List<String> = emptyList(),
        /** Drawings nothing uses any more: rows already deleted; delete their strokes files (#142). */
        val orphanedDrawingIds: List<String> = emptyList(),
    ) : UpdateEntryResult
    data object NotFound : UpdateEntryResult
}

sealed interface DeleteEntryResult {
    /** [orphanedImageIds]: image refs removed because nothing references them any more; their files must be deleted. */
    data class Deleted(
        val orphanedImageIds: List<String>,
        /** The entry's voice notes nothing else uses: refs (and markers) already deleted; delete the files. */
        val orphanedAudioIds: List<String> = emptyList(),
        /** The entry's drawings nothing else uses: rows already deleted; delete their strokes files (#142). */
        val orphanedDrawingIds: List<String> = emptyList(),
    ) : DeleteEntryResult
    data object NotFound : DeleteEntryResult
}

sealed interface FolderNameResult {
    data class Success(val folder: Folder) : FolderNameResult
    data object BlankName : FolderNameResult
    data object TooLong : FolderNameResult

    /** Another folder already has this name (ignoring case). */
    data object DuplicateName : FolderNameResult
    data object NotFound : FolderNameResult

    /** A built-in folder (the Comfort pile, #171) can't be renamed. */
    data object BuiltIn : FolderNameResult
}

sealed interface DeleteFolderResult {
    data object Deleted : DeleteFolderResult
    data object NotFound : DeleteFolderResult

    /** A built-in folder (the Comfort pile, #171) can't be deleted. */
    data object BuiltIn : DeleteFolderResult
}

sealed interface LinkEntryResult {
    data object Linked : LinkEntryResult

    /** An entry can't be linked to itself (#167). */
    data object SelfLink : LinkEntryResult

    /** Either entry no longer exists. */
    data object NotFound : LinkEntryResult
}

sealed interface FolderMembershipResult {
    data object Success : FolderMembershipResult
    data object EntryNotFound : FolderMembershipResult
    data object FolderNotFound : FolderMembershipResult
}
