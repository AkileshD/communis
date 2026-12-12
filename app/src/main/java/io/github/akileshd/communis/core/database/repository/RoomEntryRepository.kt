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
import io.github.akileshd.communis.domain.model.Letter
import io.github.akileshd.communis.domain.model.SearchQuery
import io.github.akileshd.communis.domain.model.WaitingLetters
import io.github.akileshd.communis.domain.model.SearchResult
import io.github.akileshd.communis.domain.model.UpdateEntryResult
import io.github.akileshd.communis.domain.repository.EntryRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class RoomEntryRepository @Inject constructor(
    private val db: CommunisDatabase,
    private val clock: Clock,
    private val ids: IdGenerator,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : EntryRepository {
    private val entries = db.entryDao()
    private val images = db.imageRefDao()
    private val drafts = db.draftDao()
    private val indexing = BodyIndexing(db)

    private fun today(): LocalDate = now().atZone(zone).toLocalDate()

    /** Today is read each time a list starts being shown, so a letter appears on its day (#160). */
    private fun <T> withToday(query: (LocalDate) -> Flow<T>): Flow<T> = flow { emitAll(query(today())) }

    override fun observeEntries(sort: EntrySort): Flow<List<Entry>> = withToday { today ->
        when (sort) {
            EntrySort.EXPERIENCED_ON -> entries.observeAllByExperiencedOn(today)
            EntrySort.CREATED_AT -> entries.observeAllByCreatedAt(today)
        }
    }.mapList()

    override fun observePinned(): Flow<List<Entry>> = withToday(entries::observePinned).mapList()

    override fun observeEntry(id: String): Flow<Entry?> = entries.observeById(id).map { it?.toDomain() }

    override fun observeEntriesInFolder(folderId: String, sort: EntrySort): Flow<List<Entry>> = withToday { today ->
        when (sort) {
            EntrySort.EXPERIENCED_ON -> entries.observeInFolderByExperiencedOn(folderId, today)
            EntrySort.CREATED_AT -> entries.observeInFolderByCreatedAt(folderId, today)
        }
    }.mapList()

    override fun observeWaitingLetters(): Flow<WaitingLetters> = withToday(entries::observeWaitingLetters).map { WaitingLetters(it.count, it.next) }

    override fun observeArrivedLetters(): Flow<List<Entry>> =
        withToday { today -> entries.observeArrivedLetters(today, today.atStartOfDay(zone).toInstant()) }.mapList()

    override suspend fun markLetterRead(id: String): Boolean = entries.markLetterRead(id, now(), today()) > 0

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
            rows.map { list -> today().let { today -> list.map { it.toDomain(today) } } }
        }
    }

    override suspend fun getEntry(id: String): Entry? = entries.getById(id)?.toDomain()

    override suspend fun create(content: EntryContent, draftId: String?): Entry = db.withTransaction {
        val now = now()
        val id = ids.newId()
        val owned = indexing.owned(content.body)
        val entity = EntryEntity(
            id = id,
            title = content.normalisedTitle(),
            body = content.body,
            bodyPlain = indexing.bodyPlain(content.body, owned),
            coverImageId = content.coverImageId,
            // Always assigned, so the cover stays stable if the image is removed later (#63).
            defaultCoverKey = content.defaultCoverKey ?: DefaultCoverKeys.forId(id),
            accentColor = content.accentColor,
            experiencedOn = content.experiencedOn,
            createdAt = now,
            updatedAt = now,
            pinned = false,
            pinnedAt = null,
            opensOn = content.opensOn,
        )
        entries.insert(entity)
        // Cross-refs first, then the draft goes: its notes are never unowned in between (#126).
        indexing.replaceEntryRefs(id, owned)
        draftId?.let { drafts.deleteById(it) }
        entity.toDomain()
    }

    override suspend fun update(id: String, content: EntryContent, draftId: String?): UpdateEntryResult = db.withTransaction {
        val existing = entries.getById(id) ?: return@withTransaction UpdateEntryResult.NotFound
        val owned = indexing.owned(content.body)
        val updated = existing.copy(
            title = content.normalisedTitle(),
            body = content.body,
            bodyPlain = indexing.bodyPlain(content.body, owned),
            coverImageId = content.coverImageId,
            defaultCoverKey = content.defaultCoverKey ?: existing.defaultCoverKey ?: DefaultCoverKeys.forId(id),
            accentColor = content.accentColor,
            experiencedOn = content.experiencedOn,
            updatedAt = now(),
            opensOn = content.opensOn,
            // A letter given a later date waits, and arrives, again.
            letterReadAt = existing.letterReadAt?.takeUnless { Letter.isWaiting(content.opensOn, today()) },
        )
        entries.update(updated)
        val (droppedAudio, droppedImages) = indexing.replaceEntryRefs(id, owned)
        val draftAudio = draftId?.let { db.audioDao().audioIdsForDraft(it) }.orEmpty()
        val draftImages = draftId?.let { images.imageIdsForDraft(it) }.orEmpty()
        draftId?.let { drafts.deleteById(it) }
        val oldCover = existing.coverImageId?.takeIf { it != updated.coverImageId }
        // Notes and pictures taken out of the body (or added to the draft and removed again) that nothing else uses.
        val orphanedAudio = indexing.removeUnreferencedAudio((droppedAudio + draftAudio).distinct())
        val removed = indexing.removeUnreferencedImages((droppedImages + draftImages + listOfNotNull(oldCover)).distinct())
        UpdateEntryResult.Updated(updated.toDomain(), removed.imageIds, orphanedAudio, removed.drawingIds)
    }

    override suspend fun setPinned(id: String, pinned: Boolean): Boolean =
        entries.setPinned(id, pinned, if (pinned) now() else null) > 0

    override suspend fun delete(id: String): DeleteEntryResult = db.withTransaction {
        val existing = entries.getById(id) ?: return@withTransaction DeleteEntryResult.NotFound
        val draft = drafts.getByEntryId(id)
        val audioIds = db.audioDao().audioIdsForEntry(id) + draft?.let { db.audioDao().audioIdsForDraft(it.id) }.orEmpty()
        val imageIds = images.imageIdsForEntry(id) + draft?.let { images.imageIdsForDraft(it.id) }.orEmpty() +
            listOfNotNull(existing.coverImageId, draft?.coverImageId)
        entries.deleteById(id) // cascades: folder memberships, its draft, audio and image cross-refs
        val removed = indexing.removeUnreferencedImages(imageIds.distinct())
        DeleteEntryResult.Deleted(removed.imageIds, indexing.removeUnreferencedAudio(audioIds.distinct()), removed.drawingIds)
    }

    private fun now(): Instant = clock.instant()

    private fun EntryContent.normalisedTitle(): String? = title?.trim()?.takeIf { it.isNotEmpty() }

    private fun Flow<List<EntryEntity>>.mapList(): Flow<List<Entry>> = map { list -> list.map { it.toDomain() } }
}
