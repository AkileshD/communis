package io.github.akileshd.communis.domain.model

import java.time.Instant

/** Metadata for an image file stored in app-private storage under its [id]. */
data class ImageRef(
    val id: String,
    val source: ImageSource,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val byteSize: Long,
    val createdAt: Instant,
)

/** Values are persisted by name: never rename or remove one without a migration. */
enum class ImageSource { DEVICE, IN_APP, SEARCH, CAMERA, DRAWING }

/** What callers provide when registering a newly stored image file. */
data class NewImageRef(
    val source: ImageSource,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val byteSize: Long,
)
