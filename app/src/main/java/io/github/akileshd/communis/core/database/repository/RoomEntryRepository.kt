package io.github.akileshd.communis.core.database.repository

import androidx.room.withTransaction
import io.github.akileshd.communis.core.common.IdGenerator
import io.github.akileshd.communis.core.database.CommunisDatabase
import io.github.akileshd.communis.core.database.FtsQuery
import io.github.akileshd.communis.core.database.entity.EntryEntity
import io.github.akileshd.communis.core.database.entity.EntryFolderCrossRef
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.details.StampCodec
import io.github.akileshd.communis.domain.details.ThreadRules
import io.github.akileshd.communis.domain.model.BuiltInFolder
import io.github.akileshd.communis.domain.model.LinkEntryResult
import io.github.akileshd.communis.domain.model.NewEntryRelations
import io.github.akileshd.communis.domain.model.ThreadEntry
import java.util.Locale
import io.github.akileshd.communis.core.database.columns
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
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
    private val folders = db.folderDao()
    private val diaries = db.diaryDao()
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

    override suspend fun create(content: EntryContent, draftId: String?, relations: NewEntryRelations): Entry = db.withTransaction {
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
        ).withDetails(content.details)
        entries.insert(entity)
        // Cross-refs first, then the draft goes: its notes are never unowned in between (#126).
        indexing.replaceEntryRefs(id, owned)
        // A link chosen while this was a draft (#167, #175): dropped quietly if that entry is gone.
        relations.linkToEntryId?.takeIf { it != id && entries.exists(it) }?.let { linkLocked(id, it) }
        if (relations.inComfortPile) folders.getBuiltIn(BuiltInFolder.COMFORT.key)?.let { folders.insertCrossRef(EntryFolderCrossRef(id, it.id)) }
        draftId?.let { drafts.deleteById(it) }
        (entries.getById(id) ?: entity).toDomain()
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
        ).withDetails(content.details)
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
        // Its thread shrinks with it (#167): one entry left alone is cleared.
        if (existing.threadId != null) applyThreadIds(ThreadRules.remove(threadState(id), id))
        entries.deleteById(id) // cascades: folder memberships, its draft, audio and image cross-refs
        val removed = indexing.removeUnreferencedImages(imageIds.distinct())
        DeleteEntryResult.Deleted(removed.imageIds, indexing.removeUnreferencedAudio(audioIds.distinct()), removed.drawingIds)
    }

    // --- Details row (#166–#176) ---

    override suspend fun setDetails(id: String, details: EntryDetails): Boolean {
        val c = details.columns()
        return db.withTransaction {
            val diaryId = c.diaryId?.takeIf { diaries.exists(it) }
            entries.setDetails(id, c.stamps, c.experience, c.unfinished, c.momentSec, c.momentNote, indexing.detailsPlain(details), diaryId, now()) > 0
        }
    }

    override fun observeOwnStampWords(): Flow<List<String>> = entries.observeOwnStampLists().map { lists ->
        val seen = HashSet<String>()
        lists.asSequence().flatMap { StampCodec.decode(it).asSequence() }
            .filterIsInstance<io.github.akileshd.communis.domain.details.Stamp.Custom>()
            .filter { seen.add(it.word.lowercase(Locale.ROOT)) }
            .map { it.word }
            .take(OWN_WORDS)
            .toList()
    }

    override suspend fun link(entryId: String, targetId: String): LinkEntryResult = db.withTransaction {
        if (entryId == targetId) return@withTransaction LinkEntryResult.SelfLink
        if (!entries.exists(entryId) || !entries.exists(targetId)) return@withTransaction LinkEntryResult.NotFound
        linkLocked(entryId, targetId)
    }

    /** Call inside a transaction. */
    private suspend fun linkLocked(entryId: String, targetId: String): LinkEntryResult =
        when (val r = ThreadRules.link(threadState(entryId, targetId), entryId, targetId, ids::newId)) {
            ThreadRules.LinkResult.SelfLink -> LinkEntryResult.SelfLink
            is ThreadRules.LinkResult.Changes -> {
                applyThreadIds(r.threadIds)
                LinkEntryResult.Linked
            }
        }

    override suspend fun unlink(entryId: String): Boolean = db.withTransaction {
        val changes = ThreadRules.unlink(threadState(entryId), entryId)
        applyThreadIds(changes)
        changes.isNotEmpty()
    }

    private suspend fun threadState(vararg ids: String): Map<String, String?> =
        entries.threadState(ids.toList()).associate { it.id to it.threadId }

    private suspend fun applyThreadIds(changes: Map<String, String?>) = changes.forEach { (id, thread) -> entries.setThreadId(id, thread) }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeThread(entryId: String): Flow<List<ThreadEntry>> = withToday { today ->
        entries.observeThreadIdOf(entryId).distinctUntilChanged().flatMapLatest { thread ->
            if (thread == null) flowOf(emptyList()) else entries.observeThread(thread, entryId, today).map { rows -> rows.map { it.toDomain() } }
        }
    }

    override fun searchTitles(text: String): Flow<List<SearchResult>> {
        val match = FtsQuery.buildTitles(text) ?: return flowOf(emptyList())
        return entries.searchWithText(match, null, null, null, pinnedOnly = false, hasPhoto = false)
            .map { list -> today().let { today -> list.map { it.toDomain(today) } } }
    }

    private suspend fun EntryEntity.withDetails(details: EntryDetails): EntryEntity {
        val c = details.columns()
        return copy(
            stamps = c.stamps,
            experience = c.experience,
            unfinished = c.unfinished,
            favouriteMomentSec = c.momentSec,
            favouriteMomentNote = c.momentNote,
            detailsPlain = indexing.detailsPlain(details),
            // A diary that is gone (deleted meanwhile) is dropped rather than failing the save (#233).
            diaryId = c.diaryId?.takeIf { diaries.exists(it) },
        )
    }

    private fun now(): Instant = clock.instant()

    private fun EntryContent.normalisedTitle(): String? = title?.trim()?.takeIf { it.isNotEmpty() }

    private fun Flow<List<EntryEntity>>.mapList(): Flow<List<Entry>> = map { list -> list.map { it.toDomain() } }

    private companion object {
        /** Enough own words for 8 suggestions after leaving out the 5 an entry may have (#166). */
        const val OWN_WORDS = 13
    }
}
