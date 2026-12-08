package io.github.akileshd.communis.core.database.repository

import io.github.akileshd.communis.core.common.IdGenerator
import io.github.akileshd.communis.core.database.CommunisDatabase
import io.github.akileshd.communis.core.database.entity.ImageRefEntity
import io.github.akileshd.communis.core.database.toDomain
import io.github.akileshd.communis.domain.model.ImageRef
import io.github.akileshd.communis.domain.model.NewImageRef
import io.github.akileshd.communis.domain.repository.ImageRefRepository
import java.time.Clock
import javax.inject.Inject

class RoomImageRefRepository @Inject constructor(
    db: CommunisDatabase,
    private val clock: Clock,
    private val ids: IdGenerator,
) : ImageRefRepository {
    private val images = db.imageRefDao()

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
}
