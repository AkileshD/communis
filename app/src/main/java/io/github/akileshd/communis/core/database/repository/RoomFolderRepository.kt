package io.github.akileshd.communis.core.database.repository

import androidx.room.withTransaction
import io.github.akileshd.communis.core.common.IdGenerator
import io.github.akileshd.communis.core.database.CommunisDatabase
import io.github.akileshd.communis.core.database.entity.EntryFolderCrossRef
import io.github.akileshd.communis.core.database.entity.FolderEntity
import io.github.akileshd.communis.core.database.toDomain
import io.github.akileshd.communis.domain.model.Folder
import io.github.akileshd.communis.domain.model.FolderMembershipResult
import io.github.akileshd.communis.domain.model.FolderNameResult
import io.github.akileshd.communis.domain.repository.FolderRepository
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomFolderRepository @Inject constructor(
    private val db: CommunisDatabase,
    private val clock: Clock,
    private val ids: IdGenerator,
) : FolderRepository {
    private val folders = db.folderDao()
    private val entries = db.entryDao()

    override fun observeFolders(): Flow<List<Folder>> = folders.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeFolderIdsForEntry(entryId: String): Flow<Set<String>> =
        folders.observeFolderIdsForEntry(entryId).map { it.toSet() }

    override suspend fun create(name: String): FolderNameResult {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return FolderNameResult.BlankName
        return db.withTransaction {
            val entity = FolderEntity(
                id = ids.newId(),
                name = trimmed,
                createdAt = clock.instant(),
                sortOrder = folders.maxSortOrder() + 1,
            )
            folders.insert(entity)
            FolderNameResult.Success(entity.toDomain())
        }
    }

    override suspend fun rename(id: String, name: String): FolderNameResult {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return FolderNameResult.BlankName
        return db.withTransaction {
            if (folders.rename(id, trimmed) == 0) return@withTransaction FolderNameResult.NotFound
            val folder = folders.getById(id) ?: return@withTransaction FolderNameResult.NotFound
            FolderNameResult.Success(folder.toDomain())
        }
    }

    override suspend fun delete(id: String): Boolean = folders.deleteById(id) > 0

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
}
