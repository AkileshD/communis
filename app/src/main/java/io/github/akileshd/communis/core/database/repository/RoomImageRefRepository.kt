package io.github.akileshd.communis.core.database.repository

import androidx.room.withTransaction
import io.github.akileshd.communis.core.common.IdGenerator
import io.github.akileshd.communis.core.database.CommunisDatabase
import io.github.akileshd.communis.core.database.entity.ImageRefEntity
import io.github.akileshd.communis.core.database.entity.InlineImageRow
import io.github.akileshd.communis.core.database.toDomain
import io.github.akileshd.communis.domain.model.ImageRef
import io.github.akileshd.communis.domain.model.InlineImage
import io.github.akileshd.communis.domain.model.NewImageRef
import io.github.akileshd.communis.domain.repository.ImageRefRepository
import io.github.akileshd.communis.domain.repository.RemovedMedia
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class RoomImageRefRepository @Inject constructor(
    private val db: CommunisDatabase,
    private val clock: Clock,
    private val ids: IdGenerator,
) : ImageRefRepository {
    private val images = db.imageRefDao()
    private val drawings = db.drawingDao()
    private val indexing = BodyIndexing(db)

    override suspend fun add(image: NewImageRef): ImageRef {
        require(image.width > 0 && image.height > 0) { "image dimensions must be positive" }
        require(image.byteSize >= 0) { "byte size must not be negative" }
        require(image.mimeType.isNotBlank()) { "mime type required" }
        val entity = ImageRefEntity(
            id = ids.newId(),
            source = image.source,
            width = image.width,
            height = image.height,
            mimeType = image.mimeType,
            byteSize = image.byteSize,
            createdAt = clock.instant(),
        )
        images.insert(entity)
        return entity.toDomain()
    }

    override suspend fun get(id: String): ImageRef? = images.getById(id)?.toDomain()

    override suspend fun deleteIfUnreferenced(id: String): Boolean = images.deleteIfUnreferenced(id) > 0

    override suspend fun allIds(): Set<String> = images.allIds().toSet()

    override suspend fun deleteUnreferencedCreatedBefore(before: Instant): List<String> = db.withTransaction {
        images.unreferencedIdsCreatedBefore(before.toEpochMilli()).filter { images.deleteIfUnreferenced(it) > 0 }
    }

    override fun observeInline(tokenIds: List<String>): Flow<Map<String, InlineImage>> {
        if (tokenIds.isEmpty()) return flowOf(emptyMap())
        return images.observeInline(tokenIds).map { rows -> rows.associate { it.tokenId to it.toDomain() } }
    }

    override suspend fun inline(tokenIds: List<String>): Map<String, InlineImage> =
        if (tokenIds.isEmpty()) emptyMap() else images.inline(tokenIds).associate { it.tokenId to it.toDomain() }

    override suspend fun removeUnusedInline(tokenIds: Collection<String>): RemovedMedia = db.withTransaction {
        if (tokenIds.isEmpty()) return@withTransaction RemovedMedia()
        val byDrawing = drawings.byIds(tokenIds.toList()).associateBy { it.id }
        val imageIds = tokenIds.flatMap { id -> byDrawing[id]?.let { listOf(it.renderImageId) } ?: listOf(id) }
        val removed = indexing.removeUnreferencedImages(imageIds.distinct())
        RemovedMedia(removed.imageIds, removed.drawingIds)
    }

    private fun InlineImageRow.toDomain() = InlineImage(tokenId, imageId, width, height, drawing, baseImageId)
}
