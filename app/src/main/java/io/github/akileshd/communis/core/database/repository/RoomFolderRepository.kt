package io.github.akileshd.communis.core.database.repository

import androidx.room.withTransaction
import io.github.akileshd.communis.core.common.IdGenerator
import io.github.akileshd.communis.core.database.CommunisDatabase
import io.github.akileshd.communis.core.database.entity.EntryFolderCrossRef
import io.github.akileshd.communis.core.database.entity.FolderEntity
import io.github.akileshd.communis.core.database.toDomain
import io.github.akileshd.communis.domain.model.BuiltInFolder
import io.github.akileshd.communis.domain.model.DeleteFolderResult
import io.github.akileshd.communis.domain.model.Folder
import io.github.akileshd.communis.domain.model.FolderSummary
import io.github.akileshd.communis.domain.model.FolderName
import io.github.akileshd.communis.domain.model.FolderMembershipResult
import io.github.akileshd.communis.domain.model.FolderNameResult
import io.github.akileshd.communis.domain.repository.FolderRepository
import java.time.Clock
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

class RoomFolderRepository @Inject constructor(
    private val db: CommunisDatabase,
    private val clock: Clock,
    private val ids: IdGenerator,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : FolderRepository {
    private val folders = db.folderDao()
    private val entries = db.entryDao()

    override fun observeFolders(): Flow<List<Folder>> = folders.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeFolderSummaries(): Flow<List<FolderSummary>> = flow {
        // Today is read when the list starts being shown, so a letter appears on its day (#160).
        val today = clock.instant().atZone(zone).toLocalDate()
        emitAll(
            combine(folders.observeAll(), folders.observeCounts(today)) { list, counts ->
                val byId = counts.associate { it.folderId to it.count }
                list.map { FolderSummary(it.toDomain(), byId[it.id] ?: 0) }
            },
        )
    }

    override fun observeMembers(): Flow<Map<String, Set<String>>> =
        folders.observeAllRefs().map { refs -> refs.groupBy({ it.folderId }, { it.entryId }).mapValues { it.value.toSet() } }

    override fun observeFolder(id: String): Flow<Folder?> = folders.observeById(id).map { it?.toDomain() }

    override fun observeFolderIdsForEntry(entryId: String): Flow<Set<String>> =
        folders.observeFolderIdsForEntry(entryId).map { it.toSet() }

    override suspend fun create(name: String): FolderNameResult {
        val valid = when (val v = FolderName.validate(name)) {
            FolderName.Validation.Blank -> return FolderNameResult.BlankName
            FolderName.Validation.TooLong -> return FolderNameResult.TooLong
            is FolderName.Validation.Valid -> v
        }
        return db.withTransaction {
            if (folders.getByNameKey(valid.key) != null) return@withTransaction FolderNameResult.DuplicateName
            val entity = FolderEntity(
                id = ids.newId(),
                name = valid.name,
                nameKey = valid.key,
                createdAt = clock.instant(),
                sortOrder = folders.maxSortOrder() + 1,
            )
            folders.insert(entity)
            FolderNameResult.Success(entity.toDomain())
        }
    }

    override suspend fun rename(id: String, name: String): FolderNameResult {
        val valid = when (val v = FolderName.validate(name)) {
            FolderName.Validation.Blank -> return FolderNameResult.BlankName
            FolderName.Validation.TooLong -> return FolderNameResult.TooLong
            is FolderName.Validation.Valid -> v
        }
        return db.withTransaction {
            val folder = folders.getById(id) ?: return@withTransaction FolderNameResult.NotFound
            if (folder.builtIn != null) return@withTransaction FolderNameResult.BuiltIn
            val holder = folders.getByNameKey(valid.key)
            if (holder != null && holder.id != id) return@withTransaction FolderNameResult.DuplicateName
            if (folders.rename(id, valid.name, valid.key) == 0) return@withTransaction FolderNameResult.NotFound
            val renamed = folders.getById(id) ?: return@withTransaction FolderNameResult.NotFound
            FolderNameResult.Success(renamed.toDomain())
        }
    }

    override suspend fun delete(id: String): DeleteFolderResult = db.withTransaction {
        val folder = folders.getById(id) ?: return@withTransaction DeleteFolderResult.NotFound
        when {
            folder.builtIn != null -> DeleteFolderResult.BuiltIn
            folders.deleteById(id) > 0 -> DeleteFolderResult.Deleted
            else -> DeleteFolderResult.NotFound
        }
    }

    override suspend fun addEntry(entryId: String, folderId: String): FolderMembershipResult = db.withTransaction {
        when {
            !entries.exists(entryId) -> FolderMembershipResult.EntryNotFound
            folders.getById(folderId) == null -> FolderMembershipResult.FolderNotFound
            else -> {
                folders.insertCrossRef(EntryFolderCrossRef(entryId, folderId))
                FolderMembershipResult.Success
            }
        }
    }

    override suspend fun removeEntry(entryId: String, folderId: String): Boolean =
        folders.deleteCrossRef(entryId, folderId) > 0

    override fun observeInComfortPile(entryId: String): Flow<Boolean> = folders.observeInBuiltIn(entryId, BuiltInFolder.COMFORT.key)

    override suspend fun setInComfortPile(entryId: String, inPile: Boolean): FolderMembershipResult = db.withTransaction {
        val pile = folders.getBuiltIn(BuiltInFolder.COMFORT.key) ?: return@withTransaction FolderMembershipResult.FolderNotFound
        when {
            !entries.exists(entryId) -> FolderMembershipResult.EntryNotFound
            inPile -> {
                folders.insertCrossRef(EntryFolderCrossRef(entryId, pile.id))
                FolderMembershipResult.Success
            }
            else -> {
                folders.deleteCrossRef(entryId, pile.id)
                FolderMembershipResult.Success
            }
        }
    }
}
