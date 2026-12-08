package io.github.akileshd.communis.domain.repository

import io.github.akileshd.communis.domain.model.ImageRef
import io.github.akileshd.communis.domain.model.NewImageRef

interface ImageRefRepository {
    /** Registers an image file that was already written to app-private storage. */
    suspend fun add(image: NewImageRef): ImageRef

    suspend fun get(id: String): ImageRef?

    /** Removes the ref if no entry uses it; returns true if it was removed. */
    suspend fun deleteIfUnreferenced(id: String): Boolean
}
