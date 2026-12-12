package io.github.akileshd.communis.core.database.repository

import androidx.room.withTransaction
import io.github.akileshd.communis.core.database.CommunisDatabase
import io.github.akileshd.communis.core.database.entity.DrawingEntity
import io.github.akileshd.communis.domain.model.DrawingRef
import io.github.akileshd.communis.domain.repository.DrawingRepository
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

class RoomDrawingRepository @Inject constructor(
    private val db: CommunisDatabase,
    private val clock: Clock,
) : DrawingRepository {
    private val drawings = db.drawingDao()
    private val images = db.imageRefDao()

    override suspend fun get(id: String): DrawingRef? = drawings.getById(id)?.toDomain()

    override suspend fun byRender(imageId: String): DrawingRef? = drawings.byRenderId(imageId)?.toDomain()

    override suspend fun create(id: String, baseImageId: String?, renderImageId: String, aspectRatio: Float, strokeCount: Int): DrawingRef {
        val now = clock.instant()
        val entity = DrawingEntity(id, baseImageId, renderImageId, aspectRatio, strokesFile = id, strokeCount, now, now)
        drawings.insert(entity)
        return entity.toDomain()
    }

    override suspend fun replaceRender(id: String, renderImageId: String, strokeCount: Int): String? = db.withTransaction {
        val old = drawings.getById(id) ?: throw IllegalStateException("no such drawing")
        drawings.update(old.copy(renderImageId = renderImageId, strokeCount = strokeCount, updatedAt = clock.instant()))
        drawings.moveEntryCovers(old.renderImageId, renderImageId)
        drawings.moveDraftCovers(old.renderImageId, renderImageId)
        drawings.moveEntryRefs(old.renderImageId, renderImageId)
        drawings.moveDraftRefs(old.renderImageId, renderImageId)
        old.renderImageId.takeIf { images.deleteIfUnreferenced(it) > 0 }
    }

    override suspend fun deleteUnreferencedCreatedBefore(before: Instant): List<String> = db.withTransaction {
        drawings.unreferencedCreatedBefore(before.toEpochMilli()).filter { drawings.deleteIfUnreferenced(it.id) > 0 }.map { it.strokesFile }
    }

    override suspend fun allIds(): Set<String> = drawings.allStrokesFiles().toSet()

    private fun DrawingEntity.toDomain() = DrawingRef(id, baseImageId, renderImageId, aspectRatio, strokeCount, createdAt, updatedAt)
}
