package io.github.akileshd.communis.testing

import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.audio.AudioImportResult
import io.github.akileshd.communis.core.storage.audio.AudioRejection
import io.github.akileshd.communis.core.storage.audio.AudioStore
import io.github.akileshd.communis.core.storage.audio.CommitResult
import io.github.akileshd.communis.domain.model.AudioRef
import io.github.akileshd.communis.domain.model.AudioSource
import io.github.akileshd.communis.domain.model.NewAudioRef
import io.github.akileshd.communis.domain.model.NewMarker
import io.github.akileshd.communis.domain.model.VoiceMarker
import io.github.akileshd.communis.domain.model.VoiceNote
import io.github.akileshd.communis.domain.repository.AudioRepository
import io.github.akileshd.communis.core.storage.ImportImageResult
import io.github.akileshd.communis.domain.model.DefaultCoverKeys
import io.github.akileshd.communis.domain.model.DeleteEntryResult
import io.github.akileshd.communis.domain.model.Draft
import io.github.akileshd.communis.domain.model.DraftContent
import io.github.akileshd.communis.domain.model.Entry
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.EntrySort
import io.github.akileshd.communis.domain.model.ImageRef
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.model.NewImageRef
import io.github.akileshd.communis.domain.model.SaveDraftResult
import io.github.akileshd.communis.domain.model.SearchQuery
import io.github.akileshd.communis.domain.model.SearchResult
import io.github.akileshd.communis.domain.model.UpdateEntryResult
import io.github.akileshd.communis.domain.model.WaitingLetters
import io.github.akileshd.communis.domain.repository.DraftRepository
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.repository.ImageRefRepository
import io.github.akileshd.communis.domain.repository.RemovedMedia
import io.github.akileshd.communis.domain.model.InlineImage
import io.github.akileshd.communis.core.storage.drawing.DrawingStore
import io.github.akileshd.communis.core.storage.camera.CameraFiles
import io.github.akileshd.communis.core.storage.drawing.DrawingRenderer
import io.github.akileshd.communis.domain.model.DrawingContent
import io.github.akileshd.communis.domain.model.DrawingRef
import io.github.akileshd.communis.domain.repository.DrawingRepository
import io.github.akileshd.communis.domain.text.PlainText
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.details.Stamp
import io.github.akileshd.communis.domain.details.ThreadRules
import io.github.akileshd.communis.domain.model.BuiltInFolder
import io.github.akileshd.communis.domain.model.DeleteFolderResult
import io.github.akileshd.communis.domain.model.Folder
import io.github.akileshd.communis.domain.model.FolderMembershipResult
import io.github.akileshd.communis.domain.model.FolderNameResult
import io.github.akileshd.communis.domain.model.FolderSummary
import io.github.akileshd.communis.domain.model.LinkEntryResult
import io.github.akileshd.communis.domain.model.NewEntryRelations
import io.github.akileshd.communis.domain.model.ThreadEntry
import io.github.akileshd.communis.domain.repository.FolderRepository
import java.io.File
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

const val BASE_ACCENT = 77
val T0: Instant = Instant.parse("2026-12-08T10:00:00Z")

class FakeEntryRepository : EntryRepository {
    val entries = MutableStateFlow<Map<String, Entry>>(emptyMap())
    var drafts: FakeDraftRepository? = null
    var folders: FakeFolderRepository? = null
    var failWrites = false
    private var next = 0

    fun put(e: Entry) = entries.update { it + (e.id to e) }

    /** Lists leave out letters that open after this day (#160). */
    var today: java.time.LocalDate = java.time.LocalDate.of(2026, 12, 8)
    private fun Map<String, Entry>.listed() = values.filter { e -> e.opensOn.let { it == null || it <= today } }

    override fun observeWaitingLetters(): Flow<WaitingLetters> = entries.map { m ->
        m.values.mapNotNull { it.opensOn }.filter { it > today }.let { WaitingLetters(it.size, it.minOrNull()) }
    }
    override fun observeArrivedLetters(): Flow<List<Entry>> = entries.map { m -> m.listed().filter { it.opensOn != null && it.letterReadAt == null } }
    override suspend fun markLetterRead(id: String): Boolean {
        val e = entries.value[id]?.takeIf { it.opensOn != null && it.letterReadAt == null && it.opensOn.let { d -> d == null || d <= today } } ?: return false
        put(e.copy(letterReadAt = T0))
        return true
    }

    override fun observeEntries(sort: EntrySort): Flow<List<Entry>> = entries.map { m ->
        when (sort) {
            EntrySort.EXPERIENCED_ON -> m.listed().sortedWith(compareByDescending<Entry> { it.experiencedOn }.thenByDescending { it.createdAt })
            EntrySort.CREATED_AT -> m.listed().sortedByDescending { it.createdAt }
        }
    }

    override fun observePinned(): Flow<List<Entry>> = entries.map { m -> m.listed().filter { it.pinned }.sortedByDescending { it.pinnedAt } }
    override fun observeEntry(id: String): Flow<Entry?> = entries.map { it[id] }
    override fun observeEntriesInFolder(folderId: String, sort: EntrySort): Flow<List<Entry>> = entries.map { emptyList() }
    override fun search(query: String): Flow<List<Entry>> = entries.map { emptyList() }

    /** Every search the ViewModel asked for, in order; Run queries emit [searchResults]. */
    val searchQueries = mutableListOf<SearchQuery>()
    val searchResults = MutableStateFlow<List<SearchResult>>(emptyList())
    override fun search(query: SearchQuery): Flow<List<SearchResult>> {
        searchQueries += query
        return if (query is SearchQuery.Run) searchResults else MutableStateFlow(emptyList())
    }
    override suspend fun getEntry(id: String): Entry? = entries.value[id]

    override suspend fun create(content: EntryContent, draftId: String?, relations: NewEntryRelations): Entry {
        if (failWrites) throw IllegalStateException("disk full")
        val id = "entry-${next++}"
        val e = entry(id, content)
        put(e)
        relations.linkToEntryId?.takeIf { it in entries.value }?.let { link(id, it) }
        if (relations.inComfortPile) folders?.setInComfortPile(id, true)
        draftId?.let { drafts?.discard(it) }
        return entries.value.getValue(id)
    }

    override suspend fun update(id: String, content: EntryContent, draftId: String?): UpdateEntryResult {
        if (failWrites) throw IllegalStateException("disk full")
        val old = entries.value[id] ?: return UpdateEntryResult.NotFound
        val e = entry(id, content).copy(createdAt = old.createdAt, defaultCoverKey = content.defaultCoverKey ?: old.defaultCoverKey, threadId = old.threadId)
        put(e)
        draftId?.let { drafts?.discard(it) }
        val orphan = old.coverImageId?.takeIf { it != e.coverImageId }
        return UpdateEntryResult.Updated(e, listOfNotNull(orphan))
    }

    override suspend fun setPinned(id: String, pinned: Boolean): Boolean {
        val e = entries.value[id] ?: return false
        entries.value = entries.value + (id to e.copy(pinned = pinned, pinnedAt = if (pinned) T0 else null))
        return true
    }
    val deleted = mutableListOf<String>()
    var failDelete = false

    override suspend fun delete(id: String): DeleteEntryResult {
        if (failDelete) throw IllegalStateException("db error")
        val e = entries.value[id] ?: return DeleteEntryResult.NotFound
        applyThreads(ThreadRules.remove(threadState(), id))
        entries.value = entries.value - id
        deleted += id
        return DeleteEntryResult.Deleted(listOfNotNull(e.coverImageId))
    }

    private fun entry(id: String, c: EntryContent) = Entry(
        id = id, title = c.title, body = c.body, bodyPlain = PlainText.fromMarkdown(c.body),
        coverImageId = c.coverImageId, defaultCoverKey = c.defaultCoverKey ?: DefaultCoverKeys.forId(id),
        accentColor = c.accentColor, experiencedOn = c.experiencedOn, createdAt = T0, updatedAt = T0,
        pinned = false, pinnedAt = null, opensOn = c.opensOn, details = c.details,
    )

    // --- Details (#166–#176) ---

    override suspend fun setDetails(id: String, details: EntryDetails): Boolean {
        val e = entries.value[id] ?: return false
        put(e.copy(details = details))
        return true
    }

    override fun observeOwnStampWords(): Flow<List<String>> = entries.map { m ->
        m.values.sortedByDescending { it.updatedAt }.flatMap { it.details.stamps }.filterIsInstance<Stamp.Custom>().map { it.word }.distinctBy { it.lowercase() }
    }

    private fun threadState(): Map<String, String?> = entries.value.mapValues { it.value.threadId }
    private fun applyThreads(changes: Map<String, String?>) = changes.forEach { (id, t) -> entries.value[id]?.let { put(it.copy(threadId = t)) } }
    private var threads = 0

    override suspend fun link(entryId: String, targetId: String): LinkEntryResult {
        if (entryId == targetId) return LinkEntryResult.SelfLink
        if (entryId !in entries.value || targetId !in entries.value) return LinkEntryResult.NotFound
        val r = ThreadRules.link(threadState(), entryId, targetId) { "thread-${threads++}" } as ThreadRules.LinkResult.Changes
        applyThreads(r.threadIds)
        return LinkEntryResult.Linked
    }

    override suspend fun unlink(entryId: String): Boolean = ThreadRules.unlink(threadState(), entryId).also(::applyThreads).isNotEmpty()

    override fun observeThread(entryId: String): Flow<List<ThreadEntry>> = entries.map { m ->
        val t = m[entryId]?.threadId ?: return@map emptyList()
        m.values.filter { it.threadId == t }.sortedWith(compareBy<Entry> { it.experiencedOn }.thenBy { it.createdAt }.thenBy { it.id })
            .map { ThreadEntry(it.id, it.title, it.bodyPlain, it.coverImageId, it.defaultCoverKey, it.accentColor, it.experiencedOn) }
    }

    /** Titles containing every word of [text], newest first. */
    override fun searchTitles(text: String): Flow<List<SearchResult>> = entries.map { m ->
        val words = text.lowercase().split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return@map emptyList()
        m.values.filter { e -> words.all { w -> e.title.orEmpty().lowercase().contains(w) } }
            .sortedByDescending { it.experiencedOn }
            .map { SearchResult(it.id, it.title, it.bodyPlain, it.coverImageId, it.defaultCoverKey, it.accentColor, it.experiencedOn, it.pinned, null, it.opensOn?.takeIf { d -> d > today }) }
    }

    private inline fun <T> MutableStateFlow<T>.update(f: (T) -> T) { value = f(value) }
}

class FakeDraftRepository : DraftRepository {
    val drafts = MutableStateFlow<Map<String, Draft>>(emptyMap())
    var saves = 0
    private var next = 0
    private var clock = 0L

    override fun observeLatest(): Flow<Draft?> = drafts.map { m -> m.values.maxByOrNull { it.updatedAt } }
    override suspend fun get(id: String): Draft? = drafts.value[id]
    override suspend fun getForEntry(entryId: String): Draft? = drafts.value.values.firstOrNull { it.entryId == entryId }

    override suspend fun save(id: String?, content: DraftContent): SaveDraftResult {
        saves++
        if (content.isBlank) {
            id?.let { discard(it) }
            return SaveDraftResult.Blank
        }
        val existing = id?.let { drafts.value[it] } ?: content.entryId?.let { getForEntry(it) }
        val now = T0.plusSeconds(++clock)
        val relations = content.relations.takeIf { content.entryId == null } ?: NewEntryRelations()
        val d = Draft(existing?.id ?: id ?: "draft-${next++}", content.entryId, content.title?.takeIf { it.isNotBlank() }, content.body, content.experiencedOn, existing?.createdAt ?: now, now, content.cover, content.opensOn, content.details, relations)
        drafts.value = drafts.value + (d.id to d)
        return SaveDraftResult.Saved(d)
    }

    override suspend fun discard(id: String): Boolean {
        val had = id in drafts.value
        drafts.value = drafts.value - id
        return had
    }
}

class FakeImageRefRepository : ImageRefRepository {
    val refs = mutableMapOf<String, ImageRef>()
    var referenced: (String) -> Boolean = { false }
    override suspend fun add(image: NewImageRef): ImageRef = error("not used")
    override suspend fun get(id: String): ImageRef? = refs[id]
    override suspend fun deleteIfUnreferenced(id: String): Boolean =
        if (!referenced(id) && refs.remove(id) != null) true else false

    override suspend fun allIds(): Set<String> = refs.keys.toSet()

    override suspend fun deleteUnreferencedCreatedBefore(before: Instant): List<String> =
        refs.values.filter { it.createdAt < before && !referenced(it.id) }.map { it.id }.onEach { refs.remove(it) }

    /** Emits again whenever [changes] ticks (refs is a plain map). */
    val changes = MutableStateFlow(0)
    override fun observeInline(tokenIds: List<String>): Flow<Map<String, InlineImage>> = changes.map { inlineNow(tokenIds) }
    override suspend fun inline(tokenIds: List<String>): Map<String, InlineImage> = inlineNow(tokenIds)
    private fun inlineNow(tokenIds: List<String>) = tokenIds.mapNotNull { id ->
        val d = drawings[id]
        refs[d?.renderImageId ?: id]?.let { id to InlineImage(id, it.id, it.width, it.height, drawing = d != null, baseImageId = d?.baseImageId) }
    }.toMap()

    /** Set by [FakeDrawingRepository]. A drawing is in use while [referenced] says so for its id or its render. */
    var drawings: MutableMap<String, DrawingRef> = mutableMapOf()

    override suspend fun removeUnusedInline(tokenIds: Collection<String>): RemovedMedia {
        val goneDrawings = mutableListOf<String>()
        val candidates = tokenIds.toMutableList()
        drawings.values.filter { it.id in tokenIds || it.renderImageId in tokenIds }.forEach { d ->
            if (referenced(d.id) || referenced(d.renderImageId)) {
                candidates -= d.renderImageId
            } else {
                drawings.remove(d.id)
                goneDrawings += d.id
                candidates += listOfNotNull(d.renderImageId, d.baseImageId)
            }
        }
        val held = drawings.values.flatMap { listOfNotNull(it.renderImageId, it.baseImageId) }
        return RemovedMedia(candidates.distinct().filter { it !in held && deleteIfUnreferenced(it) }, goneDrawings)
    }
}

/** Captures as real files in [dir]; the "camera app" writes to them through [fileFor]. */
class FakeCameraFiles(private val dir: File) : CameraFiles {
    private var next = 0
    var failCreate = false
    val deleted = mutableListOf<String>()
    var olderThan: Instant? = null
    override suspend fun newCapture(): CameraFiles.Capture {
        if (failCreate) throw java.io.IOException("no space")
        val name = "capture-${next++}.jpg"
        fileFor(name).createNewFile()
        return CameraFiles.Capture(name, "content://own.camera/camera/$name")
    }
    override fun fileFor(name: String): File = File(dir, name)
    override suspend fun delete(name: String) {
        deleted += name
        fileFor(name).delete()
    }
    override suspend fun deleteOlderThan(before: Instant): Int {
        olderThan = before
        return 0
    }
}

/** In-memory drawings on top of [images]; [referenced] decides what is still shown. */
class FakeDrawingRepository(private val images: FakeImageRefRepository) : DrawingRepository {
    val drawings = mutableMapOf<String, DrawingRef>()
    init {
        images.drawings = drawings
    }
    override suspend fun get(id: String): DrawingRef? = drawings[id]
    override suspend fun byRender(imageId: String): DrawingRef? = drawings.values.firstOrNull { it.renderImageId == imageId }
    override suspend fun create(id: String, baseImageId: String?, renderImageId: String, aspectRatio: Float, strokeCount: Int): DrawingRef =
        DrawingRef(id, baseImageId, renderImageId, aspectRatio, strokeCount, T0, T0).also {
            drawings[id] = it
            images.changes.value++
        }
    override suspend fun replaceRender(id: String, renderImageId: String, strokeCount: Int): String? {
        val old = drawings.getValue(id)
        drawings[id] = old.copy(renderImageId = renderImageId, strokeCount = strokeCount)
        images.changes.value++
        return old.renderImageId.also { images.refs.remove(it) }
    }
    val swept = mutableListOf<Instant>()
    override suspend fun deleteUnreferencedCreatedBefore(before: Instant): List<String> {
        swept += before
        return drawings.values.filter { it.createdAt < before && !images.referenced(it.id) }.map { it.id }.onEach { drawings.remove(it) }
    }
    override suspend fun allIds(): Set<String> = drawings.keys.toSet()
}

/** "Renders" into an empty temp file; [fail] makes it throw. */
class FakeDrawingRenderer : DrawingRenderer {
    val rendered = mutableListOf<Pair<DrawingContent, String?>>()
    var fail = false
    override suspend fun render(content: DrawingContent, aspect: Float, baseImageId: String?): File {
        if (fail) throw java.io.IOException("no space")
        rendered += content to baseImageId
        return File("/nonexistent/import/render")
    }
}

class FakeDrawingStore : DrawingStore {
    val contents = mutableMapOf<String, DrawingContent>()
    var failWrites = false
    override suspend fun write(id: String, content: DrawingContent) {
        if (failWrites) throw java.io.IOException("no space")
        contents[id] = content
    }
    override suspend fun read(id: String): DrawingContent? = contents[id]
    val deleted = mutableListOf<String>()
    override fun fileFor(id: String): File = File("/nonexistent/drawings", id)
    override suspend fun delete(ids: Collection<String>) {
        deleted += ids
        ids.forEach { contents.remove(it) }
    }
    var strayKnown: Set<String>? = null
    override suspend fun deleteStrayFiles(knownIds: Set<String>, before: Instant): Int {
        strayKnown = knownIds
        return 0
    }
}

class FakeImageStore(private val refs: FakeImageRefRepository = FakeImageRefRepository()) : ImageStore {
    var nextResult: () -> ImportImageResult = { ImportImageResult.Unsupported }
    val deleted = mutableListOf<String>()
    private var next = 0

    fun succeedWith(accent: Int) {
        nextResult = {
            val ref = ImageRef("00000000-0000-4000-8000-%012d".format(next++), ImageSource.DEVICE, 10, 10, "image/jpeg", 1, T0)
            refs.refs[ref.id] = ref
            ImportImageResult.Success(ref, accent)
        }
    }

    override suspend fun import(uri: String, source: ImageSource): ImportImageResult = nextResult()
    override suspend fun delete(ids: Collection<String>) {
        deleted += ids
        ids.forEach { files.remove(it) }
    }
    override fun fileFor(id: String): File = File("/nonexistent/images", id)

    /** Simulated image folder: file name to last-modified time. */
    val files = mutableMapOf<String, Instant>()

    /** Simulated import folder: file name to last-modified time. */
    val importFiles = mutableMapOf<String, Instant>()
    var lastImportBefore: Instant? = null

    override suspend fun deleteStrayFiles(knownIds: Set<String>, before: Instant, importBefore: Instant): Int {
        lastImportBefore = importBefore
        val stray = files.filter { (name, modified) -> name !in knownIds && modified < before }.keys
        val stale = importFiles.filter { (_, modified) -> modified < importBefore }.keys
        stray.forEach { files.remove(it) }
        stale.forEach { importFiles.remove(it) }
        return stray.size + stale.size
    }

    /** Pending-share imports: [importFileResult] decides; the source file is always "deleted". */
    var importFileResult: () -> ImportImageResult = { nextResult() }
    val importedFiles = mutableListOf<File>()
    override suspend fun importFile(file: File, source: ImageSource): ImportImageResult {
        importedFiles += file
        file.delete()
        return importFileResult()
    }

    override suspend fun accentOf(id: String): Int? = if (id in refs.refs) BASE_ACCENT else null
    override fun newImportFile(): File = File("/nonexistent/import", "pending-${next++}")
}

/** In-memory voice notes; [referenced] decides what an entry or draft still uses. */
class FakeAudioRepository : AudioRepository {
    val refs = mutableMapOf<String, AudioRef>()
    val markers = MutableStateFlow<List<VoiceMarker>>(emptyList())
    var referenced: (String) -> Boolean = { false }
    private var next = 0

    override suspend fun add(audio: NewAudioRef, markers: List<NewMarker>): AudioRef {
        val ref = AudioRef("00000000-0000-4000-8000-0000000a%04d".format(next++), audio.mimeType, audio.byteSize, audio.durationMs, audio.waveform, audio.source, T0)
        refs[ref.id] = ref
        this.markers.value = this.markers.value + markers.mapIndexed { i, m -> VoiceMarker("m-${ref.id}-$i", ref.id, m.positionMs, m.label, T0) }
        return ref
    }

    override suspend fun get(id: String): AudioRef? = refs[id]
    override fun observeNotes(ids: List<String>): Flow<Map<String, VoiceNote>> = markers.map { ms ->
        ids.mapNotNull { id -> refs[id]?.let { id to VoiceNote(it, ms.filter { m -> m.audioId == id }.sortedBy { m -> m.positionMs }) } }.toMap()
    }

    override suspend fun addMarker(audioId: String, positionMs: Long, label: String?): VoiceMarker? {
        val ref = refs[audioId] ?: return null
        val m = VoiceMarker("m${next++}", audioId, positionMs.coerceIn(0, ref.durationMs), VoiceMarker.cleanLabel(label), T0)
        markers.value = markers.value + m
        return m
    }

    override suspend fun renameMarker(markerId: String, label: String?): Boolean {
        val m = markers.value.firstOrNull { it.id == markerId } ?: return false
        markers.value = markers.value - m + m.copy(label = VoiceMarker.cleanLabel(label))
        return true
    }

    override suspend fun deleteMarker(markerId: String): Boolean {
        val before = markers.value.size
        markers.value = markers.value.filterNot { it.id == markerId }
        return markers.value.size < before
    }

    override suspend fun deleteIfUnreferenced(id: String): Boolean = !referenced(id) && refs.remove(id) != null
    override suspend fun allIds(): Set<String> = refs.keys.toSet()
    override suspend fun deleteUnreferencedCreatedBefore(before: Instant): List<String> =
        refs.values.filter { it.createdAt < before && !referenced(it.id) }.map { it.id }.onEach { refs.remove(it) }
}

class FakeAudioStore(private val repo: FakeAudioRepository = FakeAudioRepository()) : AudioStore {
    val deleted = mutableListOf<String>()
    var importResult: suspend (File) -> AudioImportResult = { AudioImportResult.Refused(AudioRejection.NotAudio) }
    var commitResult: (suspend (List<Int>, List<NewMarker>) -> CommitResult)? = null
    val imported = mutableListOf<File>()
    val committedMarkers = mutableListOf<List<NewMarker>>()
    val files = mutableMapOf<String, Instant>()

    override fun fileFor(id: String): File = File("/nonexistent/audio", id)
    override fun newRecordingFile(): File = File("/nonexistent/import", "rec-${files.size}.m4a")

    override suspend fun commitRecording(temp: File, peaks: List<Int>, markers: List<NewMarker>): CommitResult {
        committedMarkers += markers
        commitResult?.let { return it(peaks, markers) }
        return CommitResult.Saved(repo.add(NewAudioRef("audio/mp4", 1, 20_000, peaks.take(4), AudioSource.RECORDED), markers))
    }

    override suspend fun importShared(file: File, onProgress: (Float) -> Unit): AudioImportResult {
        imported += file
        onProgress(0.5f)
        return importResult(file)
    }

    override suspend fun delete(ids: Collection<String>) {
        deleted += ids
        ids.forEach { files.remove(it) }
    }

    override suspend fun deleteStrayFiles(knownIds: Set<String>, before: Instant): Int {
        val stray = files.filter { (name, modified) -> name !in knownIds && modified < before }.keys
        stray.forEach { files.remove(it) }
        return stray.size
    }
}

/** A plain entry experienced on [on]. */
fun entryOn(id: String, on: java.time.LocalDate, title: String? = id, body: String = "body of $id") = Entry(
    id = id, title = title, body = body, bodyPlain = PlainText.fromMarkdown(body), coverImageId = null, defaultCoverKey = null, accentColor = null,
    experiencedOn = on, createdAt = T0, updatedAt = T0, pinned = false, pinnedAt = null,
)

/** Folders in memory with the Comfort pile built in (#171). */
class FakeFolderRepository : FolderRepository {
    val comfort = Folder("comfort", "Comfort pile", T0, -1, BuiltInFolder.COMFORT)
    val folders = MutableStateFlow(listOf(comfort))
    val members = MutableStateFlow<Map<String, Set<String>>>(emptyMap())

    override fun observeFolders(): Flow<List<Folder>> = folders
    override fun observeFolderSummaries(): Flow<List<FolderSummary>> = folders.map { l -> l.map { FolderSummary(it, members.value[it.id].orEmpty().size) } }
    override fun observeMembers(): Flow<Map<String, Set<String>>> = members
    override fun observeFolder(id: String): Flow<Folder?> = folders.map { l -> l.firstOrNull { it.id == id } }
    override fun observeFolderIdsForEntry(entryId: String): Flow<Set<String>> = members.map { m -> m.filterValues { entryId in it }.keys }
    override suspend fun create(name: String): FolderNameResult = error("not used")
    override suspend fun rename(id: String, name: String): FolderNameResult = if (id == comfort.id) FolderNameResult.BuiltIn else error("not used")
    override suspend fun delete(id: String): DeleteFolderResult = if (id == comfort.id) DeleteFolderResult.BuiltIn else error("not used")
    override suspend fun addEntry(entryId: String, folderId: String): FolderMembershipResult {
        members.value = members.value + (folderId to (members.value[folderId].orEmpty() + entryId))
        return FolderMembershipResult.Success
    }
    override suspend fun removeEntry(entryId: String, folderId: String): Boolean {
        val had = entryId in members.value[folderId].orEmpty()
        members.value = members.value + (folderId to (members.value[folderId].orEmpty() - entryId))
        return had
    }
    override fun observeInComfortPile(entryId: String): Flow<Boolean> = members.map { entryId in it[comfort.id].orEmpty() }
    override suspend fun setInComfortPile(entryId: String, inPile: Boolean): FolderMembershipResult {
        if (inPile) addEntry(entryId, comfort.id) else removeEntry(entryId, comfort.id)
        return FolderMembershipResult.Success
    }
}
