package io.github.akileshd.communis.domain.repository

import io.github.akileshd.communis.domain.model.ImageRef
import io.github.akileshd.communis.domain.model.NewImageRef
import java.time.Instant

interface ImageRefRepository {
    /** Registers an image file that was already written to app-private storage. */
    suspend fun add(image: NewImageRef): ImageRef

    suspend fun get(id: String): ImageRef?

    /** Removes the ref if no entry and no draft uses it; returns true if it was removed. */
    suspend fun deleteIfUnreferenced(id: String): Boolean

    /** Ids of every registered image. */
    suspend fun allIds(): Set<String>

    /** Removes refs no entry or draft uses that were created before [before]; returns their ids (delete the files). */
    suspend fun deleteUnreferencedCreatedBefore(before: Instant): List<String>
}
