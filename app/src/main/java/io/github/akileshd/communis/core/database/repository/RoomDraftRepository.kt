package io.github.akileshd.communis.core.database.repository

import androidx.room.withTransaction
import io.github.akileshd.communis.core.common.IdGenerator
import io.github.akileshd.communis.core.database.CommunisDatabase
import io.github.akileshd.communis.core.database.columns
import io.github.akileshd.communis.core.database.entity.DraftEntity
import io.github.akileshd.communis.core.database.toDomain
import io.github.akileshd.communis.domain.model.Draft
import io.github.akileshd.communis.domain.model.DraftContent
import io.github.akileshd.communis.domain.model.SaveDraftResult
import io.github.akileshd.communis.domain.repository.DraftRepository
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomDraftRepository @Inject constructor(
    private val db: CommunisDatabase,
    private val clock: Clock,
    private val ids: IdGenerator,
) : DraftRepository {
    private val drafts = db.draftDao()
    private val entries = db.entryDao()
    private val indexing = BodyIndexing(db)

    override fun observeLatest(): Flow<Draft?> = drafts.observeLatest().map { it?.toDomain() }

    override suspend fun get(id: String): Draft? = drafts.getById(id)?.toDomain()

    override suspend fun getForEntry(entryId: String): Draft? = drafts.getByEntryId(entryId)?.toDomain()

    override suspend fun save(id: String?, content: DraftContent): SaveDraftResult = db.withTransaction {
        if (content.isBlank) {
            id?.let { drafts.deleteById(it) }
            return@withTransaction SaveDraftResult.Blank
        }
        val entryId = content.entryId
        if (entryId != null && !entries.exists(entryId)) return@withTransaction SaveDraftResult.EntryNotFound
        val existing = id?.let { drafts.getById(it) } ?: entryId?.let { drafts.getByEntryId(it) }
        val now = clock.instant()
        val marks = content.details.columns()
        // Only a new entry keeps relations on its draft; a saved one links at once (#175).
        val relations = content.relations.takeIf { entryId == null }
        val linkTo = relations?.linkToEntryId?.takeIf { entries.exists(it) }
        val entity = DraftEntity(
            id = existing?.id ?: id ?: ids.newId(),
            entryId = entryId,
            title = content.title?.takeIf { it.isNotBlank() },
            body = content.body,
            experiencedOn = content.experiencedOn,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            coverImageId = content.cover?.imageId,
            coverAccentColor = content.cover?.accentColor,
            opensOn = content.opensOn,
            stamps = marks.stamps,
            favouriteMomentSec = marks.momentSec,
            favouriteMomentNote = marks.momentNote,
            experience = marks.experience,
            unfinished = marks.unfinished,
            linkToEntryId = linkTo,
            inComfortPile = relations?.inComfortPile == true,
            diaryId = marks.diaryId?.takeIf { db.diaryDao().exists(it) },
        )
        drafts.upsert(entity)
        indexing.replaceDraftRefs(entity.id, indexing.owned(content.body))
        SaveDraftResult.Saved(entity.toDomain())
    }

    override suspend fun discard(id: String): Boolean = drafts.deleteById(id) > 0
}
