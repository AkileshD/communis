package io.github.akileshd.communis.domain.repository

import io.github.akileshd.communis.domain.model.ImageRef
import io.github.akileshd.communis.domain.model.InlineImage
import io.github.akileshd.communis.domain.model.NewImageRef
import java.time.Instant
import kotlinx.coroutines.flow.Flow

interface ImageRefRepository {
    /** Registers an image file that was already written to app-private storage. */
    suspend fun add(image: NewImageRef): ImageRef

    suspend fun get(id: String): ImageRef?

    /** Removes the ref if nothing uses it (cover, body, drawing; #139); returns true if it was removed. */
    suspend fun deleteIfUnreferenced(id: String): Boolean

    /** Ids of every registered image. */
    suspend fun allIds(): Set<String>

    /** Removes refs nothing uses that were created before [before]; returns their ids (delete the files). */
    suspend fun deleteUnreferencedCreatedBefore(before: Instant): List<String>

    /** Inline token ids (#136) → what to show; unknown ids are absent. Emits again when images or drawings change. */
    fun observeInline(tokenIds: List<String>): Flow<Map<String, InlineImage>>

    suspend fun inline(tokenIds: List<String>): Map<String, InlineImage>

    /**
     * For inline token ids taken out of a body (an image, or a drawing and its render and base):
     * removes whatever nothing uses any more. Returns what to delete from disk.
     */
    suspend fun removeUnusedInline(tokenIds: Collection<String>): RemovedMedia
}

/** Image files and drawing strokes files whose rows are already gone. */
data class RemovedMedia(val imageIds: List<String> = emptyList(), val drawingIds: List<String> = emptyList())
