package io.github.akileshd.communis.feature.backup.data

import android.content.Context
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.core.common.IoDispatcher
import io.github.akileshd.communis.core.crypto.BackupCipher
import io.github.akileshd.communis.core.database.ComfortPile
import io.github.akileshd.communis.domain.model.BuiltInDiary
import io.github.akileshd.communis.domain.model.DiaryName
import io.github.akileshd.communis.feature.backup.domain.PhoneDiary
import io.github.akileshd.communis.domain.model.BuiltInFolder
import io.github.akileshd.communis.core.database.UnreadableJournal
import io.github.akileshd.communis.core.datastore.AppPreferencesRepository
import io.github.akileshd.communis.core.storage.BackupImageCheck
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.SweepGate
import io.github.akileshd.communis.core.storage.audio.AudioStore
import io.github.akileshd.communis.core.storage.drawing.DrawingStore
import io.github.akileshd.communis.feature.backup.domain.BackupMerge
import io.github.akileshd.communis.feature.backup.domain.BackupValidation
import io.github.akileshd.communis.feature.backup.domain.MergeSummary
import io.github.akileshd.communis.feature.backup.domain.PhoneFolder
import io.github.akileshd.communis.feature.backup.domain.PhoneState
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.time.Clock
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/** Why an import stopped; each is one calm line on screen (DESIGN.md → Phase 5). */
enum class ImportProblem { WrongPassword, Damaged, TooLarge, NotABackup, Newer, NoSpace, Unreadable }

sealed interface ExportResult {
    data class Done(val files: Int, val name: String?) : ExportResult

    /** [removed]: the half-written document was deleted (#198 g). */
    data class Cancelled(val removed: Boolean) : ExportResult
    data class Failed(val removed: Boolean) : ExportResult
}

/** A checked backup waiting for the user's Add (#195: nothing changes before that). */
data class PreparedImport(
    val journal: JournalDto,
    val facts: MediaFacts,
    val files: Map<String, File>,
    val summary: MergeSummary,
)

sealed interface OpenResult {
    data class Ready(val prepared: PreparedImport) : OpenResult
    data class Refused(val problem: ImportProblem) : OpenResult
}

sealed interface CommitResult {
    data class Added(val summary: MergeSummary) : CommitResult
    data object Failed : CommitResult

    /** Key-loss restore couldn't set the unreadable journal aside; nothing was created. */
    data object NotMoved : CommitResult
}

/**
 * Backup export and import (DECISIONS.md #192–#198, ARCHITECTURE.md → Backup). Both hold the
 * [SweepGate]. Export streams rows and files through the zip into [BackupCipher] straight into the
 * user's document. Import reads into `filesDir/backup-import/`, checks everything, and changes the
 * journal only in [commit], in one transaction.
 */
@Singleton
class BackupService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: BackupRepository,
    private val images: ImageStore,
    private val audio: AudioStore,
    private val drawings: DrawingStore,
    private val media: BackupMediaCheck,
    private val unreadable: UnreadableJournal,
    private val gate: SweepGate,
    private val prefs: AppPreferencesRepository,
    private val clock: Clock,
    private val zone: ZoneId,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val tempDir: File get() = File(context.filesDir, TEMP_DIR)

    /** `communis-YYYY-MM-DD.communis` for today (#192). */
    fun suggestedName(): String = "communis-${clock.instant().atZone(zone).toLocalDate()}.communis"

    /** Every start: an import never outlives its process (#198 b). */
    suspend fun clearLeftovers() = withContext(io) { tempDir.deleteRecursively() }

    /** Exports to [uri] (made by ACTION_CREATE_DOCUMENT). The caller clears [password] afterwards. */
    suspend fun export(
        uri: String,
        password: CharArray,
        cancelled: () -> Boolean,
        onProgress: (done: Int, total: Int) -> Unit,
    ): ExportResult = withContext(io) {
        gate.mutex.withLock {
            try {
                val journal = repository.snapshot()
                val sources = journal.images.map { ArchiveSource(BackupPaths.of(MediaKind.Image, it.id), images.fileFor(it.id)) } +
                    journal.audio.map { ArchiveSource(BackupPaths.of(MediaKind.Audio, it.id), audio.fileFor(it.id)) } +
                    journal.drawings.map { ArchiveSource(BackupPaths.of(MediaKind.Strokes, it.strokesFile), drawings.fileFor(it.strokesFile)) }
                val total = sources.size
                onProgress(0, total)
                val withFacts = sources.map { it to BackupArchive.facts(it.file) }
                val journalBytes = BackupJson.json.encodeToString(JournalDto.serializer(), journal).toByteArray(Charsets.UTF_8)
                val manifest = ManifestDto(
                    formatVersion = BackupValidation.FORMAT_VERSION,
                    appVersion = appVersion(),
                    schemaVersion = BackupValidation.SCHEMA_VERSION,
                    createdAt = clock.millis(),
                    counts = CountsDto(
                        journal.entries.size, journal.drafts.size, journal.folders.size, journal.images.size,
                        journal.audio.size, journal.markers.size, journal.drawings.size, journal.diaries.size,
                    ),
                    files = listOf(FileDto(BackupPaths.JOURNAL, journalBytes.size.toLong(), BackupArchive.sha256(journalBytes))) +
                        withFacts.map { (s, f) -> FileDto(s.path, f.size, f.sha256) },
                )
                val manifestBytes = BackupJson.json.encodeToString(ManifestDto.serializer(), manifest).toByteArray(Charsets.UTF_8)
                val header = BackupCipher.newHeader(SecureRandom())
                val key = BackupCipher.deriveKey(password, header)
                val out = context.contentResolver.openOutputStream(uri.toUri(), "wt") ?: throw IOException("cannot open document")
                BackupCipher.encrypt(out.buffered(OUT_BUFFER), key, header).use { encrypted ->
                    BackupArchive.write(encrypted, manifestBytes, journalBytes, withFacts) { done ->
                        if (cancelled()) throw ExportCancelled()
                        onProgress(done, total)
                    }
                }
                prefs.setLastBackupAt(clock.millis())
                ExportResult.Done(total, displayName(uri))
            } catch (e: CancellationException) {
                deleteDocument(uri)
                throw e
            } catch (e: ExportCancelled) {
                ExportResult.Cancelled(deleteDocument(uri))
            } catch (e: IOException) {
                ExportResult.Failed(deleteDocument(uri))
            } catch (e: SecurityException) {
                ExportResult.Failed(deleteDocument(uri))
            } catch (e: IllegalArgumentException) {
                ExportResult.Failed(deleteDocument(uri))
            } catch (e: java.security.GeneralSecurityException) {
                ExportResult.Failed(deleteDocument(uri))
            }
        }
    }

    suspend fun deleteDocumentAsync(uri: String): Boolean = withContext(io) { deleteDocument(uri) }

    /** Deletes a half-written backup; false if that failed (the screen then says it may be incomplete). */
    fun deleteDocument(uri: String): Boolean = try {
        DocumentsContract.deleteDocument(context.contentResolver, uri.toUri())
    } catch (e: IOException) {
        false
    } catch (e: SecurityException) {
        false
    } catch (e: IllegalArgumentException) {
        false
    } catch (e: UnsupportedOperationException) {
        false
    }

    /**
     * Opens [uri] (ACTION_OPEN_DOCUMENT) with [password]: decrypts, reads, validates every file and
     * plans the merge. Changes nothing in the journal. The caller clears [password] afterwards.
     */
    suspend fun open(
        uri: String,
        password: CharArray,
        keyLoss: Boolean,
        onProgress: (done: Int, total: Int) -> Unit,
    ): OpenResult = withContext(io) {
        gate.mutex.withLock {
            tempDir.deleteRecursively()
            try {
                val size = documentSize(uri)
                if (size != null && size > BackupLimits.MAX_FILE_BYTES) return@withLock OpenResult.Refused(ImportProblem.TooLarge)
                if (size != null && freeBytes() < size + size / FREE_SPACE_MARGIN) {
                    return@withLock OpenResult.Refused(ImportProblem.NoSpace)
                }
                val input = context.contentResolver.openInputStream(uri.toUri()) ?: return@withLock OpenResult.Refused(ImportProblem.Unreadable)
                var manifest: ManifestDto? = null
                val read = BackupCipher.decrypt(input.buffered(OUT_BUFFER), password).use { plain ->
                    BackupArchive.read(
                        plain,
                        tempDir,
                        parseManifest = { bytes -> BackupValidation.manifest(bytes).let { (dto, files) -> manifest = dto; files } },
                        onFile = onProgress,
                    )
                }
                val m = manifest ?: return@withLock OpenResult.Refused(ImportProblem.Damaged)
                val journal = BackupValidation.journal(read.journal, m.schemaVersion)
                val mediaPaths = read.files.keys
                BackupValidation.check(m, journal, mediaPaths)
                val facts = checkMedia(journal, read.files) ?: return@withLock OpenResult.Refused(ImportProblem.Damaged)
                // Under key loss the journal can't be read: plan against the new, empty one (#195).
                val phone = if (keyLoss) EMPTY_PHONE else repository.phoneState()
                val summary = BackupMerge.plan(phone, journal).summary
                OpenResult.Ready(PreparedImport(journal, facts, read.files, summary))
            } catch (e: CancellationException) {
                tempDir.deleteRecursively()
                throw e
            } catch (e: Exception) {
                tempDir.deleteRecursively()
                OpenResult.Refused(problemOf(e))
            }
        }
    }

    private suspend fun checkMedia(journal: JournalDto, files: Map<String, File>): MediaFacts? {
        val imageFacts = HashMap<String, ImageFacts>()
        journal.images.forEach { i ->
            val file = files[BackupPaths.of(MediaKind.Image, i.id)] ?: return null
            when (val c = media.image(file)) {
                is BackupImageCheck.Ok -> imageFacts[i.id] = ImageFacts(c.width, c.height, MIME_JPEG, c.byteSize)
                else -> return null
            }
        }
        val audioFacts = HashMap<String, AudioFacts>()
        journal.audio.forEach { a ->
            val file = files[BackupPaths.of(MediaKind.Audio, a.id)] ?: return null
            audioFacts[a.id] = media.audio(file) ?: return null
        }
        val strokes = HashMap<String, Int>()
        journal.drawings.forEach { d ->
            val file = files[BackupPaths.of(MediaKind.Strokes, d.strokesFile)] ?: return null
            strokes[d.strokesFile] = media.strokes(file) ?: return null
        }
        return MediaFacts(imageFacts, audioFacts, strokes)
    }

    /** Adds the prepared backup in one transaction; files rename into place inside it. */
    suspend fun commit(prepared: PreparedImport): CommitResult = withContext(io) { gate.mutex.withLock { commitLocked(prepared) } }

    /**
     * Key-loss restore (#195): sets the unreadable journal aside, then adds the backup to a new one.
     * If the move fails nothing is created and [CommitResult.NotMoved] says so.
     */
    suspend fun restoreAfterKeyLoss(prepared: PreparedImport): CommitResult = withContext(io) {
        gate.mutex.withLock {
            if (!unreadable.moveAside()) {
                tempDir.deleteRecursively()
                return@withLock CommitResult.NotMoved
            }
            commitLocked(prepared)
        }
    }

    private suspend fun commitLocked(prepared: PreparedImport): CommitResult {
            val placed = ArrayList<File>()
            try {
                val plan = repository.commit(prepared.journal, prepared.facts) { plan ->
                    fun place(path: String, target: File) {
                        val from = prepared.files[path] ?: throw IOException("missing file")
                        target.parentFile?.mkdirs()
                        if (target.exists() && !target.delete()) throw IOException("cannot replace stray file")
                        if (!from.renameTo(target)) throw IOException("cannot move file into place")
                        placed += target
                    }
                    plan.images.forEach { place(BackupPaths.of(MediaKind.Image, it.id), images.fileFor(it.id)) }
                    plan.audio.forEach { place(BackupPaths.of(MediaKind.Audio, it.id), audio.fileFor(it.id)) }
                    plan.drawings.forEach { place(BackupPaths.of(MediaKind.Strokes, it.strokesFile), drawings.fileFor(it.strokesFile)) }
                }
                return CommitResult.Added(plan.summary)
            } catch (e: CancellationException) {
                placed.forEach { it.delete() }
                throw e
            } catch (e: Exception) {
                // The transaction rolled back; nothing names these files.
                placed.forEach { it.delete() }
                return CommitResult.Failed
            } finally {
                tempDir.deleteRecursively()
            }
    }

    /** Throws away a prepared import (Cancel, or the screen went away). */
    suspend fun discard() = withContext(io) { gate.mutex.withLock { tempDir.deleteRecursively() } }

    /** Space the system could give us, counting cache it may clear (API 26+). */
    private fun freeBytes(): Long = try {
        val storage = context.getSystemService(StorageManager::class.java)
        storage.getAllocatableBytes(storage.getUuidForPath(context.filesDir))
    } catch (e: IOException) {
        Long.MAX_VALUE
    }

    fun displayName(uri: String): String? = try {
        context.contentResolver.query(uri.toUri(), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
        }
    } catch (e: SecurityException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private class ExportCancelled : IOException("cancelled")

    private fun documentSize(uri: String): Long? = try {
        context.contentResolver.query(uri.toUri(), arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }
    } catch (e: SecurityException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun appVersion(): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: UNKNOWN
    } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
        UNKNOWN
    }

    companion object {
        const val TEMP_DIR = "backup-import"
        private const val OUT_BUFFER = 256 * 1024
        private const val FREE_SPACE_MARGIN = 10L
        private const val MIME_JPEG = "image/jpeg"
        private const val UNKNOWN = "unknown"

        /** A new journal: nothing but its Comfort pile (ComfortPile.callback makes it on create). */
        private val EMPTY_PHONE = PhoneState(
            entryIds = emptySet(), draftIds = emptySet(), editDraftEntryIds = emptySet(),
            folders = listOf(PhoneFolder(COMFORT_PLACEHOLDER, ComfortPile.NAME_KEY, BuiltInFolder.COMFORT.key)), maxSortOrder = 0,
            imageIds = emptySet(), audioIds = emptySet(), markerIds = emptySet(), drawingIds = emptySet(),
            strokesFiles = emptySet(), threadSizes = emptyMap(),
            // …and the four built-in diaries (Diaries.callback, #233).
            diaries = BuiltInDiary.entries.map { PhoneDiary("diary-${it.key}", DiaryName.keyOf(it.defaultName), it.key) },
            maxDiarySortOrder = BuiltInDiary.entries.size - 1,
        )
        private const val COMFORT_PLACEHOLDER = "comfort"

        fun problemOf(e: Throwable): ImportProblem = when (e) {
            is BackupCipher.BackupCipherException.WrongPassword -> ImportProblem.WrongPassword
            is BackupCipher.BackupCipherException.NotABackup -> ImportProblem.NotABackup
            is BackupCipher.BackupCipherException.Unsupported -> ImportProblem.Newer
            is BackupCipher.BackupCipherException.Damaged -> ImportProblem.Damaged
            is ArchiveException.Newer -> ImportProblem.Newer
            is ArchiveException.TooLarge -> ImportProblem.TooLarge
            is ArchiveException.Damaged -> ImportProblem.Damaged
            is java.util.zip.ZipException -> ImportProblem.Damaged
            is SecurityException -> ImportProblem.Unreadable
            is java.io.FileNotFoundException -> ImportProblem.Unreadable
            is OutOfMemoryError -> ImportProblem.TooLarge
            is IOException -> if (e.message?.contains("ENOSPC") == true) ImportProblem.NoSpace else ImportProblem.Unreadable
            else -> ImportProblem.Damaged
        }
    }
}
