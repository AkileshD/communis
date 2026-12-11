package io.github.akileshd.communis.core.database.entity

/** One resolved inline token (ImageRefDao.observeInline). */
data class InlineImageRow(
    val tokenId: String,
    val imageId: String,
    val width: Int,
    val height: Int,
    val drawing: Boolean,
    val baseImageId: String?,
)
