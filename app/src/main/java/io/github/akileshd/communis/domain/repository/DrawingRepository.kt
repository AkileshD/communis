package io.github.akileshd.communis.domain.repository

import io.github.akileshd.communis.domain.model.DrawingRef
import java.time.Instant

/** Editable drawings (DECISIONS.md #142). Strokes files are `DrawingStore`'s job. */
interface DrawingRepository {
    suspend fun get(id: String): DrawingRef?

    /** The drawing whose current render is [imageId] (a cover that was drawn on), or null. */
    suspend fun byRender(imageId: String): DrawingRef?

    /** Registers a new drawing under [id] (its strokes file already has that name). */
    suspend fun create(id: String, baseImageId: String?, renderImageId: String, aspectRatio: Float, strokeCount: Int): DrawingRef

    /**
     * A re-edited drawing: shows [renderImageId] from now on, everywhere (bodies and covers that
     * named the old render follow). Returns the old render's id if its ref is gone (delete the file).
     */
    suspend fun replaceRender(id: String, renderImageId: String, strokeCount: Int): String?

    /** Removes drawings nothing shows, created before [before]; returns their ids (delete the strokes files). */
    suspend fun deleteUnreferencedCreatedBefore(before: Instant): List<String>

    suspend fun allIds(): Set<String>
}
