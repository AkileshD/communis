package io.github.akileshd.communis.core.storage

import io.github.akileshd.communis.domain.model.ImageRef
import io.github.akileshd.communis.domain.model.ImageSource
import java.io.File
import java.time.Instant

/** App-private image files (`filesDir/images/<uuid>`) and the import pipeline (ARCHITECTURE.md -> Storage). */
interface ImageStore {
    /**
     * Copies the image at [uri] (a content Uri from the Photo Picker/SAF) into app-private storage:
     * size-checked, magic bytes checked, bounded decode, downscaled to [ImageScaling.MAX_EDGE],
     * re-encoded as JPEG (all metadata dropped), then registered as an [ImageRef].
     */
    suspend fun import(uri: String, source: ImageSource): ImportImageResult

    /**
     * Same pipeline for a file already copied into the import folder by [newImportFile] (a pending
     * share) or a camera capture (#141). Refuses any file outside those two folders. Always deletes [file], whatever the result.
     */
    suspend fun importFile(file: File, source: ImageSource): ImportImageResult

    /** A new, not yet existing file in the import folder (`cacheDir/import/<uuid>`). */
    fun newImportFile(): File

    /** Deletes image files (e.g. orphaned covers). Missing files are ignored. */
    suspend fun delete(ids: Collection<String>)

    /**
     * Deletes files in the image folder whose name is not in [knownIds] and that were last modified
     * before [before] (an import may be in progress), and import-folder files modified before
     * [importBefore] (the process start: nothing from an earlier process can still be pending).
     * Returns how many files were deleted.
     */
    suspend fun deleteStrayFiles(knownIds: Set<String>, before: Instant, importBefore: Instant): Int

    /** The accent colour of a stored image, as computed at import; null if it can't be read. */
    suspend fun accentOf(id: String): Int?

    /** Location of a stored image, for the image loader. */
    fun fileFor(id: String): File

    /**
     * Checks an image from a backup in place (DECISIONS.md #198 c): JPEG only, a bounded decode, and
     * a re-encode keeping the file (and so its id) when it carries metadata or is over 2560 px.
     */
    suspend fun checkBackupImage(file: File): BackupImageCheck = BackupImageCheck.Refused
}

sealed interface ImportImageResult {
    data class Success(val image: ImageRef, val accentColor: Int) : ImportImageResult

    /** Not a supported image format (checked by magic bytes). */
    data object Unsupported : ImportImageResult

    /** Over the byte or pixel limit. */
    data object TooLarge : ImportImageResult

    /** Could not read, decode or store it. [cause] is kept for debugging, never shown or logged with content. */
    data class Failed(val cause: Throwable) : ImportImageResult
}

/** What [ImageStore.checkBackupImage] found; the sizes are read from the file, never from the backup (#193). */
sealed interface BackupImageCheck {
    data class Ok(val width: Int, val height: Int, val byteSize: Long) : BackupImageCheck
    data object Refused : BackupImageCheck
    data object TooLarge : BackupImageCheck
}
