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

    /** Deletes image files (e.g. orphaned covers). Missing files are ignored. */
    suspend fun delete(ids: Collection<String>)

    /**
     * Deletes files in the image folder whose name is not in [knownIds], and leftover import temp
     * files, but only those last modified before [before] (an import may be in progress). Returns
     * how many files were deleted.
     */
    suspend fun deleteStrayFiles(knownIds: Set<String>, before: Instant): Int

    /** Location of a stored image, for the image loader. */
    fun fileFor(id: String): File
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
