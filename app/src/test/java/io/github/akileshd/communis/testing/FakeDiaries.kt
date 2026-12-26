package io.github.akileshd.communis.testing

import io.github.akileshd.communis.domain.model.BuiltInDiary
import io.github.akileshd.communis.domain.model.Diary
import io.github.akileshd.communis.domain.model.DiaryName
import io.github.akileshd.communis.domain.model.DiaryResult
import io.github.akileshd.communis.domain.model.DiaryRow
import io.github.akileshd.communis.domain.model.DiarySummary
import io.github.akileshd.communis.domain.repository.DiaryRepository
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Diaries over a [FakeEntryRepository]: the four built-ins to start with, the same rules as Room's (#233). */
class FakeDiaryRepository(private val entries: FakeEntryRepository = FakeEntryRepository()) : DiaryRepository {
    val list = MutableStateFlow(BuiltInDiary.entries.mapIndexed { i, b -> Diary("diary-${b.key}", b.defaultName, i, Instant.EPOCH, b) })
    private var next = 0

    private fun ordered(l: List<Diary>) = l.sortedWith(compareBy({ it.hidden }, { it.sortOrder }, { it.createdAt }, { it.id }))

    override fun diaries(): Flow<List<Diary>> = list.map(::ordered)

    override fun summaries(): Flow<List<DiarySummary>> = combine(list, entries.entries) { l, e ->
        ordered(l).map { d -> DiarySummary(d, e.values.count { it.details.diaryId == d.id }) }
    }

    override fun observeVisibleDiaryEntryCount(): Flow<Int> = combine(list, entries.entries) { l, e ->
        val visible = l.filterNot { it.hidden }.map { it.id }.toSet()
        e.values.count { it.details.diaryId == null || it.details.diaryId in visible }
    }

    override fun diaryRows(diaryId: String?): Flow<List<DiaryRow>> = entries.entries.map { e ->
        e.values.filter { it.details.diaryId == diaryId }
            .sortedWith(compareByDescending<io.github.akileshd.communis.domain.model.Entry> { it.experiencedOn }.thenByDescending { it.createdAt })
            .map { DiaryRow(it.id, it.title, it.bodyPlain.take(240), it.coverImageId, it.defaultCoverKey, it.accentColor, it.experiencedOn, it.createdAt, it.pinned, it.details, false, it.threadId != null, false) }
    }

    override suspend fun setDiary(entryId: String, diaryId: String?): Boolean {
        val e = entries.entries.value[entryId] ?: return false
        if (diaryId != null && list.value.none { it.id == diaryId }) return false
        entries.entries.value = entries.entries.value + (entryId to e.copy(details = e.details.copy(diaryId = diaryId)))
        return true
    }

    private fun check(name: String, except: String? = null): Pair<DiaryResult?, DiaryName.Validation.Valid?> =
        when (val v = DiaryName.validate(name)) {
            DiaryName.Validation.Blank -> DiaryResult.BlankName to null
            DiaryName.Validation.TooLong -> DiaryResult.TooLong to null
            is DiaryName.Validation.Valid ->
                if (DiaryName.isReserved(v.key, list.value.firstOrNull { it.id == except }?.let { DiaryName.keyOf(it.name) }) || list.value.any { it.id != except && DiaryName.keyOf(it.name) == v.key }) DiaryResult.DuplicateName to null else null to v
        }

    override suspend fun create(name: String): DiaryResult {
        if (list.value.size >= DiaryName.MAX_DIARIES) return DiaryResult.Full
        val (error, v) = check(name)
        if (error != null || v == null) return error ?: DiaryResult.BlankName
        val d = Diary("own-${next++}", v.name, (list.value.maxOfOrNull { it.sortOrder } ?: -1) + 1, Instant.EPOCH)
        list.value = list.value + d
        return DiaryResult.Success(d)
    }

    override suspend fun rename(id: String, name: String): DiaryResult {
        val d = list.value.firstOrNull { it.id == id } ?: return DiaryResult.NotFound
        if (d.builtIn != null) return DiaryResult.BuiltIn
        val (error, v) = check(name, except = id)
        if (error != null || v == null) return error ?: DiaryResult.BlankName
        val renamed = d.copy(name = v.name)
        list.value = list.value.map { if (it.id == id) renamed else it }
        return DiaryResult.Success(renamed)
    }

    override suspend fun delete(id: String): DiaryResult {
        val d = list.value.firstOrNull { it.id == id } ?: return DiaryResult.NotFound
        if (d.builtIn != null) return DiaryResult.BuiltIn
        list.value = list.value - d
        entries.entries.value = entries.entries.value.mapValues { (_, e) -> if (e.details.diaryId == id) e.copy(details = e.details.copy(diaryId = null)) else e }
        return DiaryResult.Success(d)
    }

    override suspend fun setHidden(id: String, hidden: Boolean): DiaryResult {
        val d = list.value.firstOrNull { it.id == id && it.builtIn != null } ?: return DiaryResult.NotFound
        val changed = d.copy(hidden = hidden)
        list.value = list.value.map { if (it.id == id) changed else it }
        return DiaryResult.Success(changed)
    }

    override suspend fun reorder(ids: List<String>) {
        list.value = list.value.map { d -> ids.indexOf(d.id).takeIf { it >= 0 }?.let { d.copy(sortOrder = it) } ?: d }
    }
}
