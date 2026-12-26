package io.github.akileshd.communis.core.database.repository

import androidx.room.withTransaction
import io.github.akileshd.communis.core.common.IdGenerator
import io.github.akileshd.communis.core.database.CommunisDatabase
import io.github.akileshd.communis.core.database.dao.DiaryRowEntity
import io.github.akileshd.communis.core.database.detailsOf
import io.github.akileshd.communis.core.database.entity.DiaryEntity
import io.github.akileshd.communis.core.database.toDomain
import io.github.akileshd.communis.domain.model.Diary
import io.github.akileshd.communis.domain.model.DiaryName
import io.github.akileshd.communis.domain.model.DiaryResult
import io.github.akileshd.communis.domain.model.DiaryRow
import io.github.akileshd.communis.domain.model.DiarySummary
import io.github.akileshd.communis.domain.repository.DiaryRepository
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

class RoomDiaryRepository @Inject constructor(
    private val db: CommunisDatabase,
    private val clock: Clock,
    private val ids: IdGenerator,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : DiaryRepository {
    private val diaries = db.diaryDao()
    private val entries = db.entryDao()

    private fun today(): LocalDate = clock.instant().atZone(zone).toLocalDate()

    /** Today is read when a list starts being shown, so a letter appears on its day (#160). */
    private fun <T> withToday(query: (LocalDate) -> Flow<T>): Flow<T> = flow { emitAll(query(today())) }

    override fun diaries(): Flow<List<Diary>> = diaries.observeAll().map { list -> list.map { it.toDomain() } }

    override fun summaries(): Flow<List<DiarySummary>> = withToday { today ->
        combine(diaries.observeAll(), diaries.observeCounts(today)) { list, counts ->
            val byId = counts.associate { it.diaryId to it.count }
            list.sortedWith(compareBy({ it.sortOrder }, { it.createdAt }, { it.id })).map { DiarySummary(it.toDomain(), byId[it.id] ?: 0) }
        }
    }

    override fun observeVisibleDiaryEntryCount(): Flow<Int> = withToday(diaries::observeVisibleEntryCount)

    override fun diaryRows(diaryId: String?): Flow<List<DiaryRow>> =
        withToday { today -> diaries.observeRows(diaryId, today) }.map { rows -> rows.map { it.toDomain() } }

    override suspend fun setDiary(entryId: String, diaryId: String?): Boolean = db.withTransaction {
        if (diaryId != null && diaries.getById(diaryId) == null) return@withTransaction false
        diaries.setEntryDiary(entryId, diaryId, clock.instant()) > 0
    }

    override suspend fun create(name: String): DiaryResult {
        val valid = when (val v = DiaryName.validate(name)) {
            DiaryName.Validation.Blank -> return DiaryResult.BlankName
            DiaryName.Validation.TooLong -> return DiaryResult.TooLong
            is DiaryName.Validation.Valid -> v
        }
        return db.withTransaction {
            if (diaries.count() >= DiaryName.MAX_DIARIES) return@withTransaction DiaryResult.Full
            if (DiaryName.isReserved(valid.key) || diaries.getByNameKey(valid.key) != null) return@withTransaction DiaryResult.DuplicateName
            val entity = DiaryEntity(
                id = ids.newId(),
                name = valid.name,
                nameKey = valid.key,
                builtIn = null,
                hidden = false,
                sortOrder = diaries.maxSortOrder() + 1,
                createdAt = clock.instant(),
            )
            diaries.insert(entity)
            DiaryResult.Success(entity.toDomain())
        }
    }

    override suspend fun rename(id: String, name: String): DiaryResult {
        val valid = when (val v = DiaryName.validate(name)) {
            DiaryName.Validation.Blank -> return DiaryResult.BlankName
            DiaryName.Validation.TooLong -> return DiaryResult.TooLong
            is DiaryName.Validation.Valid -> v
        }
        return db.withTransaction {
            val existing = diaries.getById(id) ?: return@withTransaction DiaryResult.NotFound
            if (existing.builtIn != null) return@withTransaction DiaryResult.BuiltIn
            if (DiaryName.isReserved(valid.key, existing.nameKey)) return@withTransaction DiaryResult.DuplicateName
            val clash = diaries.getByNameKey(valid.key)
            if (clash != null && clash.id != id) return@withTransaction DiaryResult.DuplicateName
            diaries.rename(id, valid.name, valid.key)
            DiaryResult.Success(existing.copy(name = valid.name, nameKey = valid.key).toDomain())
        }
    }

    override suspend fun delete(id: String): DiaryResult = db.withTransaction {
        val existing = diaries.getById(id) ?: return@withTransaction DiaryResult.NotFound
        if (existing.builtIn != null) return@withTransaction DiaryResult.BuiltIn
        // The FKs (ON DELETE SET NULL) take its entries and drafts out of it.
        diaries.deleteUserDiary(id)
        DiaryResult.Success(existing.toDomain())
    }

    override suspend fun setHidden(id: String, hidden: Boolean): DiaryResult = db.withTransaction {
        val existing = diaries.getById(id) ?: return@withTransaction DiaryResult.NotFound
        if (existing.builtIn == null) return@withTransaction DiaryResult.NotFound
        diaries.setHidden(id, hidden)
        DiaryResult.Success(existing.copy(hidden = hidden).toDomain())
    }

    override suspend fun reorder(ids: List<String>) = db.withTransaction {
        ids.forEachIndexed { index, id -> diaries.setSortOrder(id, index) }
    }

    private fun DiaryRowEntity.toDomain() = DiaryRow(
        id = id,
        title = title,
        bodyPrefix = bodyPrefix,
        coverImageId = coverImageId,
        defaultCoverKey = defaultCoverKey,
        accentColor = accentColor,
        experiencedOn = experiencedOn,
        createdAt = createdAt,
        pinned = pinned,
        details = detailsOf(stamps, experience, unfinished, favouriteMomentSec, favouriteMomentNote),
        hasVoice = hasVoice,
        inThread = inThread,
        inComfortPile = inComfortPile,
    )
}
