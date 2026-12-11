package io.github.akileshd.communis.core.database.repository

import androidx.room.withTransaction
import io.github.akileshd.communis.core.common.IdGenerator
import io.github.akileshd.communis.core.database.CommunisDatabase
import io.github.akileshd.communis.core.database.FtsQuery
import io.github.akileshd.communis.core.database.entity.EntryEntity
import io.github.akileshd.communis.core.database.toDomain
import io.github.akileshd.communis.domain.model.DefaultCoverKeys
import io.github.akileshd.communis.domain.model.DeleteEntryResult
import io.github.akileshd.communis.domain.model.Entry
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.EntrySort
import io.github.akileshd.communis.domain.model.SearchQuery
import io.github.akileshd.communis.domain.model.SearchResult
import io.github.akileshd.communis.domain.model.UpdateEntryResult
import io.github.akileshd.communis.domain.repository.EntryRepository
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class RoomEntryRepository @Inject constructor(
    private val db: CommunisDatabase,
    private val clock: Clock,
    private val ids: IdGenerator,
) : EntryRepository {
    private val entries = db.entryDao()
    private val images = db.imageRefDao()
    private val drafts = db.draftDao()
    private val indexing = AudioIndexing(db.audioDao())

    override fun observeEntries(sort: EntrySort): Flow<List<Entry>> = when (sort) {
        EntrySort.EXPERIENCED_ON -> entries.observeAllByExperiencedOn()
        EntrySort.CREATED_AT -> entries.observeAllByCreatedAt()
    }.mapList()

    override fun observePinned(): Flow<List<Entry>> = entries.observePinned().mapList()

    override fun observeEntry(id: String): Flow<Entry?> = entries.observeById(id).map { it?.toDomain() }

    override fun observeEntriesInFolder(folderId: String, sort: EntrySort): Flow<List<Entry>> = when (sort) {
        EntrySort.EXPERIENCED_ON -> entries.observeInFolderByExperiencedOn(folderId)
        EntrySort.CREATED_AT -> entries.observeInFolderByCreatedAt(folderId)
    }.mapList()

    override fun search(query: String): Flow<List<Entry>> {
        val match = FtsQuery.build(query) ?: return flowOf(emptyList())
        return entries.search(match).mapList()
    }

    override fun search(query: SearchQuery): Flow<List<SearchResult>> = when (query) {
        SearchQuery.Idle, SearchQuery.InvalidRange, SearchQuery.NoTerms -> flowOf(emptyList())
        is SearchQuery.Run -> {
            val rows = query.match?.let { match ->
                entries.searchWithText(match, query.from, query.to, query.folderId, query.pinnedOnly, query.hasPhoto)
            } ?: entries.searchFiltersOnly(query.from, query.to, query.folderId, query.pinnedOnly, query.hasPhoto)
            rows.map { list -> list.map { it.toDomain() } }
        }
    }

    override suspend fun getEntry(id: String): Entry? = entries.getById(id)?.toDomain()

    override suspend fun create(content: EntryContent, draftId: String?): Entry = db.withTransaction {
        val now = now()
        val id = ids.newId()
        val voiceIds = indexing.knownVoiceIds(content.body)
        val entity = EntryEntity(
            id = id,
            title = content.normalisedTitle(),
            body = content.body,
            bodyPlain = indexing.bodyPlain(content.body, voiceIds),
            coverImageId = content.coverImageId,
            // Always assigned, so the cover stays stable if the image is removed later (#63).
            defaultCoverKey = content.defaultCoverKey ?: DefaultCoverKeys.forId(id),
            accentColor = content.accentColor,
            experiencedOn = content.experiencedOn,
            createdAt = now,
            updatedAt = now,
            pinned = false,
            pinnedAt = null,
        )
        entries.insert(entity)
        // Cross-refs first, then the draft goes: its notes are never unowned in between (#126).
        indexing.replaceEntryRefs(id, voiceIds)
        draftId?.let { drafts.deleteById(it) }
        entity.toDomain()
    }

    override suspend fun update(id: String, content: EntryContent, draftId: String?): UpdateEntryResult = db.withTransaction {
        val existing = entries.getById(id) ?: return@withTransaction UpdateEntryResult.NotFound
        val voiceIds = indexing.knownVoiceIds(content.body)
        val updated = existing.copy(
            title = content.normalisedTitle(),
            body = content.body,
            bodyPlain = indexing.bodyPlain(content.body, voiceIds),
            coverImageId = content.coverImageId,
            defaultCoverKey = content.defaultCoverKey ?: existing.defaultCoverKey ?: DefaultCoverKeys.forId(id),
            accentColor = content.accentColor,
            experiencedOn = content.experiencedOn,
            updatedAt = now(),
        )
        entries.update(updated)
        val droppedAudio = indexing.replaceEntryRefs(id, voiceIds)
        val draftAudio = draftId?.let { db.audioDao().audioIdsForDraft(it) }.orEmpty()
        draftId?.let { drafts.deleteById(it) }
        val oldCover = existing.coverImageId?.takeIf { it != updated.coverImageId }
        val orphaned = oldCover?.let { removeIfUnreferenced(it) }
        // Notes taken out of the body (or recorded into the draft and removed again) that nothing else uses.
        val orphanedAudio = indexing.removeUnreferenced((droppedAudio + draftAudio).distinct())
        UpdateEntryResult.Updated(updated.toDomain(), listOfNotNull(orphaned), orphanedAudio)
    }

    override suspend fun setPinned(id: String, pinned: Boolean): Boolean =
        entries.setPinned(id, pinned, if (pinned) now() else null) > 0

    override suspend fun delete(id: String): DeleteEntryResult = db.withTransaction {
        val existing = entries.getById(id) ?: return@withTransaction DeleteEntryResult.NotFound
        val audioIds = db.audioDao().audioIdsForEntry(id) +
            drafts.getByEntryId(id)?.let { db.audioDao().audioIdsForDraft(it.id) }.orEmpty()
        entries.deleteById(id) // cascades: folder memberships, its draft, audio cross-refs
        val orphaned = existing.coverImageId?.let { removeIfUnreferenced(it) }
        DeleteEntryResult.Deleted(listOfNotNull(orphaned), indexing.removeUnreferenced(audioIds.distinct()))
    }

    /** Returns [imageId] if its ref was removed. */
    private suspend fun removeIfUnreferenced(imageId: String): String? =
        imageId.takeIf { images.deleteIfUnreferenced(it) > 0 }

    private fun now(): Instant = clock.instant()

    private fun EntryContent.normalisedTitle(): String? = title?.trim()?.takeIf { it.isNotEmpty() }

    private fun Flow<List<EntryEntity>>.mapList(): Flow<List<Entry>> = map { list -> list.map { it.toDomain() } }
}
