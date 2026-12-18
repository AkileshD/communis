package io.github.akileshd.communis.feature.backup.auto.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.core.crypto.BackupCipher
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.audio.AudioStore
import io.github.akileshd.communis.core.storage.drawing.DrawingStore
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.feature.backup.auto.domain.AutoFormatException
import io.github.akileshd.communis.feature.backup.auto.domain.AutoHeaders
import io.github.akileshd.communis.feature.backup.auto.domain.AutoKeyring
import io.github.akileshd.communis.feature.backup.auto.domain.AutoKeys
import io.github.akileshd.communis.feature.backup.auto.domain.AutoNames
import io.github.akileshd.communis.feature.backup.auto.domain.Ceiling
import io.github.akileshd.communis.feature.backup.auto.domain.Fingerprint
import io.github.akileshd.communis.feature.backup.auto.domain.LeftOutDto
import io.github.akileshd.communis.feature.backup.auto.domain.LeftOutReason
import io.github.akileshd.communis.feature.backup.auto.domain.LeftOutStrip
import io.github.akileshd.communis.feature.backup.auto.domain.Rotation
import io.github.akileshd.communis.feature.backup.auto.domain.SnapshotManifestDto
import io.github.akileshd.communis.feature.backup.auto.domain.SnapshotMediaDto
import io.github.akileshd.communis.feature.backup.auto.domain.toHex
import io.github.akileshd.communis.feature.backup.data.BackupArchive
import io.github.akileshd.communis.feature.backup.data.BackupJson
import io.github.akileshd.communis.feature.backup.data.BackupLimits
import io.github.akileshd.communis.feature.backup.data.BackupPaths
import io.github.akileshd.communis.feature.backup.data.BackupRepository
import io.github.akileshd.communis.feature.backup.data.CountsDto
import io.github.akileshd.communis.feature.backup.data.FileDto
import io.github.akileshd.communis.feature.backup.data.JournalDto
import io.github.akileshd.communis.feature.backup.data.ManifestDto
import io.github.akileshd.communis.feature.backup.data.MediaKind
import io.github.akileshd.communis.feature.backup.domain.BackupValidation
import io.github.akileshd.communis.feature.updates.data.InstalledVersion
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.LocalDate
import java.util.zip.ZipInputStream
import javax.inject.Inject
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

/** What a long run is doing, for the progress line (B9). */
sealed interface AutoProgress {
    data object Preparing : AutoProgress
    data class SavingPhotos(val done: Int, val total: Int) : AutoProgress
    data object Checking : AutoProgress
    data object Restoring : AutoProgress
}

sealed interface WriteOutcome {
    data object Unchanged : WriteOutcome
    data object TooLarge : WriteOutcome
    data class Written(
        val name: String,
        val atMillis: Long,
        val fingerprint: String,
        val folderBytes: Long,
        val voiceOff: Int,
        val voiceOverCeiling: Int,
        val photosOverCeiling: Int,
    ) : WriteOutcome
}

/** A media file the journal names that isn't on the phone (#199 d): the run fails. */
class MissingMediaFile : IOException("a media file is missing")

/** One snapshot for the Restore list; [manifest] null when it can't be opened with the keys at hand. */
data class SnapshotInfo(val name: String, val manifest: SnapshotManifestDto?) {
    val beforeRestore: Boolean get() = AutoNames.isBeforeRestore(name)
    val openable: Boolean get() = manifest != null
    val photos: Int get() = manifest?.media?.count { BackupPaths.parse(it.path)?.first == MediaKind.Image } ?: 0
    val voiceNotes: Int get() = manifest?.media?.count { BackupPaths.parse(it.path)?.first == MediaKind.Audio } ?: 0
}

/** A snapshot checked from end to end (#239): its journal without what it left out, and its media files in [files]. */
data class PreparedRestore(val name: String, val createdAt: Long, val journal: JournalDto, val files: Map<String, File>, val leftOut: Int)

/**
 * Automatic backups' folder work (DECISIONS.md #235–#239). Callers hold the backup mutex
 * ([io.github.akileshd.communis.core.storage.SweepGate]); this class never takes it.
 */
class AutoBackupEngine internal constructor(
    private val repository: BackupRepository,
    private val images: ImageStore,
    private val audio: AudioStore,
    private val drawings: DrawingStore,
    private val encoder: BackupImageEncoder,
    private val versionCode: Long,
    private val clock: Clock,
    private val scratch: File,
) {
    @Inject constructor(
        @ApplicationContext context: Context,
        repository: BackupRepository,
        images: ImageStore,
        audio: AudioStore,
        drawings: DrawingStore,
        encoder: BitmapBackupImageEncoder,
        installed: InstalledVersion,
        clock: Clock,
    ) : this(repository, images, audio, drawings, encoder, installed.code, clock, File(context.cacheDir, SCRATCH))

    private val random = SecureRandom()

    private data class Source(val path: String, val kind: MediaKind, val file: File, val photo: Boolean)

    private data class Stored(val file: File, val temp: Boolean, val size: Long, val sha256: String)

    /**
     * One run (#237): unless [force], nothing is written when the journal's fingerprint equals the
     * newest snapshot's. [beforeRestore] writes the safety copy; [dropOtherKeys] (Start over) deletes
     * snapshots made with another key once the new one is verified.
     */
    suspend fun write(
        folder: BackupFolder,
        keys: AutoKeys,
        keyring: ByteArray,
        includeVoice: Boolean,
        lastFingerprint: String?,
        force: Boolean,
        beforeRestore: Boolean = false,
        dropOtherKeys: Boolean = false,
        progress: (AutoProgress) -> Unit = {},
    ): WriteOutcome {
        progress(AutoProgress.Preparing)
        scratch.deleteRecursively()
        scratch.mkdirs()
        try {
            cleanTemps(folder)
            val names = folder.list(Area.Root).map { it.name }.filter(AutoNames::isSnapshot)
            val manifests = names.associateWith { readManifest(folder, it, keys) }
            val journal = repository.snapshot()
            val leftOut = ArrayList<LeftOutDto>()
            val sources = sources(journal, includeVoice, leftOut)
            val fingerprint = Fingerprint.of(journal, sources.map { it.path })
            val newest = names.filterNot(AutoNames::isBeforeRestore).maxOrNull()?.let { manifests[it] }
            if (!force && newest != null && newest.fingerprint == fingerprint && (lastFingerprint == null || lastFingerprint == fingerprint)) {
                return WriteOutcome.Unchanged
            }

            // What stays in the folder after this run, whatever the new snapshot holds.
            val regular = names.filterNot(AutoNames::isBeforeRestore).sortedDescending()
            val keptOld = when {
                beforeRestore -> regular
                else -> regular.take(Rotation.KEEP - 1) + names.filter(AutoNames::isBeforeRestore).sortedDescending().take(1)
            }.filter { !dropOtherKeys || manifests[it] != null }
            val known = HashMap<String, SnapshotMediaDto>()
            manifests.values.filterNotNull().forEach { m -> m.media.forEach { known[it.blob] = it } }
            val blobFiles = folder.list(Area.Blobs).associate { it.name to it.size }
            val keptBlobs = keptOld.mapNotNull { manifests[it] }.flatMap { m -> m.media.map { it.blob } }.toSet()
            val rootSizes = folder.list(Area.Root).associate { it.name to it.size }
            val fixed = AutoKeyring.SIZE + keptOld.sumOf { rootSizes[it] ?: 0 } +
                keptBlobs.sumOf { blobFiles[AutoNames.blobFile(it)] ?: 0 } + estimateSnapshot(journal, sources.size)

            // Name every file; prepare the copies a new blob needs.
            val order = mediaOrder(journal)
            val chosen = ArrayList<Pair<Source, String>>()
            val stored = HashMap<String, Stored>()
            sources.forEach { s ->
                coroutineContext.ensureActive()
                if (!s.file.exists()) throw MissingMediaFile()
                val blob = s.file.inputStream().buffered().use(keys::blobName)
                chosen += s to blob
                val reuse = known[blob]?.takeIf { blobFiles[AutoNames.blobFile(blob)] == blobBytes(it.size) }
                if (reuse != null) {
                    stored[blob] = Stored(s.file, false, reuse.size, reuse.sha256)
                } else if (blob !in stored) {
                    val (file, temp) = if (s.photo) encoder.storedCopy(s.file, File(scratch, blob)) else s.file to false
                    val (size, sha) = sizeAndSha(file)
                    stored[blob] = Stored(file, temp, size, sha)
                }
            }
            val candidates = chosen.map { (s, blob) ->
                Ceiling.Candidate(s.path, blob, blobBytes(stored.getValue(blob).size), s.kind == MediaKind.Audio, s.photo, order[s.path] ?: Long.MIN_VALUE)
            }
            val fit = Ceiling.fit(fixed, keptBlobs, candidates) ?: return WriteOutcome.TooLarge
            fit.dropped.forEach { leftOut += LeftOutDto(it.path, LeftOutReason.OVER_CEILING.name) }

            // New blobs.
            val toWrite = fit.kept.map { it.blob }.distinct().filter { blob ->
                val k = known[blob]
                !(k != null && blobFiles[AutoNames.blobFile(blob)] == blobBytes(k.size))
            }
            toWrite.forEachIndexed { i, blob ->
                coroutineContext.ensureActive()
                progress(AutoProgress.SavingPhotos(i, toWrite.size))
                val st = stored.getValue(blob)
                folder.write(Area.Blobs, AutoNames.blobFile(blob)) { out ->
                    val prefix = AutoHeaders.newPrefix(random)
                    val header = AutoHeaders.blob(prefix)
                    out.write(header)
                    BackupCipher.encryptKeyed(out, keys.snapshotKey, header, AutoHeaders.CHUNK_SIZE, prefix).use { enc ->
                        st.file.inputStream().use { it.copyTo(enc, COPY_BUFFER) }
                    }
                }
            }
            progress(AutoProgress.SavingPhotos(toWrite.size, toWrite.size))

            // The snapshot.
            val at = clock.instant()
            val journalBytes = BackupJson.json.encodeToString(JournalDto.serializer(), journal).toByteArray(Charsets.UTF_8)
            val manifest = SnapshotManifestDto(
                formatVersion = FORMAT_VERSION,
                versionCode = versionCode,
                schemaVersion = BackupValidation.SCHEMA_VERSION,
                createdAt = at.toEpochMilli(),
                beforeRestore = beforeRestore,
                counts = countsOf(journal),
                fingerprint = fingerprint,
                journal = FileDto(BackupPaths.JOURNAL, journalBytes.size.toLong(), BackupArchive.sha256(journalBytes)),
                media = fit.kept.map { c -> stored.getValue(c.blob).let { SnapshotMediaDto(c.path, c.blob, it.size, it.sha256) } },
                leftOut = leftOut,
            )
            val manifestBytes = BackupJson.json.encodeToString(SnapshotManifestDto.serializer(), manifest).toByteArray(Charsets.UTF_8)
            var name = AutoNames.snapshot(at, beforeRestore)
            var bump = 1L
            while (name in names) name = AutoNames.snapshot(at.plusSeconds(bump++), beforeRestore)
            progress(AutoProgress.Checking)
            folder.write(Area.Root, name) { out ->
                val prefix = AutoHeaders.newPrefix(random)
                val header = AutoHeaders.snapshot(keyring, prefix)
                out.write(header)
                BackupCipher.encryptKeyed(out, keys.snapshotKey, header, AutoHeaders.CHUNK_SIZE, prefix).use { enc ->
                    // The Phase 5 zip layout with no media: manifest first, then the journal (#235).
                    java.util.zip.ZipOutputStream(enc).use { zip ->
                        for ((entry, bytes) in listOf(BackupPaths.MANIFEST to manifestBytes, BackupPaths.JOURNAL to journalBytes)) {
                            zip.putNextEntry(java.util.zip.ZipEntry(entry).apply { method = java.util.zip.ZipEntry.DEFLATED })
                            zip.write(bytes)
                            zip.closeEntry()
                        }
                    }
                }
            }

            // Verified by reading it back before anything old goes (#237).
            try {
                verify(folder, name, keys, manifest)
            } catch (e: IOException) {
                folder.delete(Area.Root, name)
                throw e
            }

            // Rotation, then blobs no snapshot names.
            val doomed = buildList {
                if (beforeRestore) addAll(Rotation.beforeRestoreToDelete(names + name))
                else addAll(Rotation.snapshotsToDelete(names + name))
                if (dropOtherKeys) addAll(names.filter { manifests[it] == null })
            }.distinct()
            doomed.forEach { folder.delete(Area.Root, it) }
            val remaining = (names + name) - doomed.toSet()
            val all = manifests + (name to manifest)
            if (remaining.all { all[it] != null }) {
                val named = remaining.flatMap { n -> all.getValue(n)?.media.orEmpty().map { it.blob } }.toSet()
                Rotation.blobsToPrune(folder.list(Area.Blobs).map { it.name }, named).forEach { folder.delete(Area.Blobs, it) }
            }
            val total = folder.list(Area.Root).sumOf { it.size } + folder.list(Area.Blobs).sumOf { it.size }
            return WriteOutcome.Written(
                name, at.toEpochMilli(), fingerprint, total,
                voiceOff = leftOut.count { it.reason == LeftOutReason.VOICE_OFF.name },
                voiceOverCeiling = fit.dropped.count { it.voice },
                photosOverCeiling = fit.dropped.count { it.photo },
            )
        } finally {
            scratch.deleteRecursively()
        }
    }

    /** The snapshots in the folder, newest first, each opened as far as its manifest. */
    fun list(folder: BackupFolder, keys: AutoKeys): List<SnapshotInfo> =
        folder.list(Area.Root).map { it.name }.filter(AutoNames::isSnapshot).sortedDescending()
            .map { SnapshotInfo(it, readManifest(folder, it, keys)) }

    /** The key ring inside a snapshot's header (the password slot travels with every snapshot, #236). */
    fun keyringOf(folder: BackupFolder, name: String): ByteArray = folder.openRead(Area.Root, name).buffered().use { AutoHeaders.readSnapshot(it).second }

    /**
     * Checks one snapshot from end to end into [dir] (#239): header and key, every chunk, the manifest,
     * the journal with the app's rules, every blob's tag, size and hash. Any failure throws; nothing on
     * the phone changes here.
     */
    /**
     * Decrypts and checks snapshot [name] into [dir]. A file the snapshot left out stays in the journal when
     * [onPhone] finds it on this phone (the phone's file wins, #239); only files neither has are taken out.
     */
    suspend fun prepareRestore(
        folder: BackupFolder,
        keys: AutoKeys,
        name: String,
        dir: File,
        onPhone: (path: String) -> File? = { null },
        progress: (AutoProgress) -> Unit = {},
    ): PreparedRestore {
        progress(AutoProgress.Checking)
        dir.deleteRecursively()
        dir.mkdirs()
        var manifest: SnapshotManifestDto? = null
        val read = openSnapshot(folder, name, keys).use { plain ->
            BackupArchive.read(
                plain, dir,
                parseManifest = { bytes -> parseManifest(bytes).let { manifest = it; mapOf(BackupPaths.JOURNAL to (it.journal.size to it.journal.sha256)) } },
                onFile = { _, _ -> },
            )
        }
        val m = manifest ?: throw AutoFormatException.Damaged("no manifest")
        val onThisPhone = m.leftOut.mapNotNull { left -> onPhone(left.path)?.takeIf { it.isFile }?.let { left.path to it } }.toMap()
        val removed = m.leftOut.map { it.path }.toSet() - onThisPhone.keys
        val journal = LeftOutStrip.strip(BackupValidation.journal(read.journal, m.schemaVersion), removed)
        val needed = (journal.images.map { BackupPaths.of(MediaKind.Image, it.id) } + journal.audio.map { BackupPaths.of(MediaKind.Audio, it.id) } +
            journal.drawings.map { BackupPaths.of(MediaKind.Strokes, it.strokesFile) }).toSet()
        val files = LinkedHashMap<String, File>()
        onThisPhone.forEach { (path, file) -> if (path in needed) files[path] = file }
        val wanted = m.media.filter { it.path in needed && it.path !in files }
        wanted.forEachIndexed { i, media ->
            coroutineContext.ensureActive()
            progress(AutoProgress.SavingPhotos(i, wanted.size))
            val (kind, id) = BackupPaths.parse(media.path) ?: throw AutoFormatException.Damaged("path")
            val target = File(dir, "${kind.folder}-$id")
            readBlob(folder, keys, media, kind.maxBytes, target)
            files[media.path] = target
        }
        BackupValidation.check(ManifestDto(1, "", m.schemaVersion, m.createdAt, countsOf(journal), emptyList()), journal, files.keys)
        return PreparedRestore(name, m.createdAt, journal, files, removed.size)
    }

    private fun readBlob(folder: BackupFolder, keys: AutoKeys, media: SnapshotMediaDto, max: Long, target: File) {
        if (media.size > max) throw AutoFormatException.Damaged("blob too large")
        folder.openRead(Area.Blobs, AutoNames.blobFile(media.blob)).buffered().use { input ->
            val (header, params) = AutoHeaders.readBlob(input)
            val sha = MessageDigest.getInstance("SHA-256")
            var size = 0L
            BackupCipher.decryptKeyed(input, keys.snapshotKey, header, params.chunkSize, params.noncePrefix).use { plain ->
                FileOutputStream(target).use { out ->
                    val buf = ByteArray(COPY_BUFFER)
                    while (true) {
                        val n = plain.read(buf)
                        if (n < 0) break
                        size += n
                        if (size > media.size) throw AutoFormatException.Damaged("blob longer than listed")
                        sha.update(buf, 0, n)
                        out.write(buf, 0, n)
                    }
                }
            }
            if (size != media.size || sha.digest().toHex() != media.sha256) throw AutoFormatException.Damaged("blob hash")
        }
    }

    private suspend fun verify(folder: BackupFolder, name: String, keys: AutoKeys, expected: SnapshotManifestDto) {
        val dir = File(scratch, "verify").apply { deleteRecursively(); mkdirs() }
        var read: SnapshotManifestDto? = null
        openSnapshot(folder, name, keys).use { plain ->
            BackupArchive.read(
                plain, dir,
                parseManifest = { bytes -> parseManifest(bytes).let { read = it; mapOf(BackupPaths.JOURNAL to (it.journal.size to it.journal.sha256)) } },
                onFile = { _, _ -> },
            )
        }
        if (read != expected) throw AutoFormatException.Damaged("manifest differs")
        val blobs = folder.list(Area.Blobs).associate { it.name to it.size }
        expected.media.forEach { if (blobs[AutoNames.blobFile(it.blob)] != blobBytes(it.size)) throw AutoFormatException.Damaged("blob missing") }
        dir.deleteRecursively()
    }

    /** Header, key ring and key check, then the authenticated plaintext. */
    private fun openSnapshot(folder: BackupFolder, name: String, keys: AutoKeys): InputStream {
        val input = folder.openRead(Area.Root, name).buffered(COPY_BUFFER)
        try {
            val (header, keyring, params) = AutoHeaders.readSnapshot(input)
            if (!AutoKeyring.parse(keyring).keyId.contentEquals(keys.keyId)) throw AutoFormatException.WrongPassword()
            return BackupCipher.decryptKeyed(input, keys.snapshotKey, header, params.chunkSize, params.noncePrefix)
        } catch (e: Exception) {
            input.close()
            throw e
        }
    }

    /** The manifest only (the first zip entry), or null when the snapshot can't be opened with [keys]. */
    fun readManifest(folder: BackupFolder, name: String, keys: AutoKeys): SnapshotManifestDto? = try {
        openSnapshot(folder, name, keys).use { plain ->
            val zip = ZipInputStream(plain)
            val entry = zip.nextEntry
            if (entry == null || entry.name != BackupPaths.MANIFEST) null else parseManifest(zip.readBounded(BackupLimits.MAX_MANIFEST_BYTES))
        }
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    /** Strict: unknown keys, bad paths, bad blob names or sizes all refuse the manifest. */
    private fun parseManifest(bytes: ByteArray): SnapshotManifestDto {
        val m = try {
            BackupJson.json.decodeFromString(SnapshotManifestDto.serializer(), bytes.toString(Charsets.UTF_8))
        } catch (e: kotlinx.serialization.SerializationException) {
            throw AutoFormatException.Damaged("manifest")
        } catch (e: IllegalArgumentException) {
            throw AutoFormatException.Damaged("manifest")
        }
        if (m.formatVersion != FORMAT_VERSION) throw AutoFormatException.Unsupported()
        if (m.schemaVersion !in BackupValidation.MIN_SCHEMA_VERSION..BackupValidation.SCHEMA_VERSION) throw AutoFormatException.Unsupported()
        val paths = HashSet<String>()
        m.media.forEach { media ->
            val (kind, _) = BackupPaths.parse(media.path) ?: throw AutoFormatException.Damaged("media path")
            if (!paths.add(media.path) || !AutoNames.isBlob(AutoNames.blobFile(media.blob)) || media.size !in 0..kind.maxBytes ||
                !HEX64.matches(media.sha256)
            ) {
                throw AutoFormatException.Damaged("media entry")
            }
        }
        m.leftOut.forEach { l ->
            if (BackupPaths.parse(l.path) == null || LeftOutReason.entries.none { it.name == l.reason } || !paths.add(l.path)) {
                throw AutoFormatException.Damaged("left out")
            }
        }
        if (m.journal.path != BackupPaths.JOURNAL || m.journal.size !in 0..BackupLimits.MAX_JOURNAL_BYTES) throw AutoFormatException.Damaged("journal entry")
        return m
    }

    /** Deletes what a stopped run left behind (#235). */
    private fun cleanTemps(folder: BackupFolder) {
        Area.entries.forEach { area -> folder.list(area).filter { AutoNames.isTemp(it.name) }.forEach { folder.delete(area, it.name) } }
    }

    private fun sources(journal: JournalDto, includeVoice: Boolean, leftOut: MutableList<LeftOutDto>): List<Source> = buildList {
        journal.images.forEach { i ->
            val path = BackupPaths.of(MediaKind.Image, i.id)
            when (i.source) {
                ImageSource.SEARCH.name, ImageSource.IN_APP.name -> leftOut += LeftOutDto(path, LeftOutReason.SEARCH_COVER.name)
                else -> add(Source(path, MediaKind.Image, images.fileFor(i.id), photo = true))
            }
        }
        journal.audio.forEach { a ->
            val path = BackupPaths.of(MediaKind.Audio, a.id)
            if (includeVoice) add(Source(path, MediaKind.Audio, audio.fileFor(a.id), photo = false))
            else leftOut += LeftOutDto(path, LeftOutReason.VOICE_OFF.name)
        }
        journal.drawings.map { it.strokesFile }.distinct().forEach { s ->
            add(Source(BackupPaths.of(MediaKind.Strokes, s), MediaKind.Strokes, drawings.fileFor(s), photo = false))
        }
    }

    /** Each media file's newest day of use (entry or draft): what drops first under the ceiling (#238). */
    private fun mediaOrder(journal: JournalDto): Map<String, Long> {
        val order = HashMap<String, Long>()
        fun use(path: String, day: String) {
            val d = LocalDate.parse(day).toEpochDay()
            order[path] = maxOf(order[path] ?: Long.MIN_VALUE, d)
        }
        val drawingImages = journal.drawings.associate { it.id to it.renderImageId }
        fun scan(body: String, cover: String?, day: String) {
            cover?.let { use(BackupPaths.of(MediaKind.Image, it), day) }
            BodyTokens.voiceIds(body).forEach { use(BackupPaths.of(MediaKind.Audio, it), day) }
            BodyTokens.imageIds(body).forEach { id -> use(BackupPaths.of(MediaKind.Image, drawingImages[id] ?: id), day) }
        }
        journal.entries.forEach { scan(it.body, it.coverImageId, it.experiencedOn) }
        journal.drafts.forEach { scan(it.body, it.coverImageId, it.experiencedOn) }
        return order
    }

    private fun estimateSnapshot(journal: JournalDto, media: Int): Long =
        BackupJson.json.encodeToString(JournalDto.serializer(), journal).length.toLong() + media * MANIFEST_PER_FILE + MANIFEST_BASE

    private fun sizeAndSha(file: File): Pair<Long, String> {
        val sha = MessageDigest.getInstance("SHA-256")
        var size = 0L
        file.inputStream().use { input ->
            val buf = ByteArray(COPY_BUFFER)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                sha.update(buf, 0, n)
                size += n
            }
        }
        return size to sha.digest().toHex()
    }

    private fun InputStream.readBounded(max: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(COPY_BUFFER)
        var size = 0L
        while (true) {
            val n = read(buf)
            if (n < 0) break
            size += n
            if (size > max) throw AutoFormatException.Damaged("manifest too large")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    companion object {
        const val FORMAT_VERSION = 1
        const val SCRATCH = "auto-backup"
        private const val COPY_BUFFER = 64 * 1024
        private const val MANIFEST_PER_FILE = 220L
        private const val MANIFEST_BASE = 4_096L
        private val HEX64 = Regex("[0-9a-f]{64}")

        /** A blob's size on disk for [plainBytes] stored. */
        fun blobBytes(plainBytes: Long): Long = AutoHeaders.BLOB_HEADER_SIZE + BackupCipher.encryptedSize(plainBytes, AutoHeaders.CHUNK_SIZE)

        fun countsOf(j: JournalDto) = CountsDto(
            j.entries.size, j.drafts.size, j.folders.size, j.images.size, j.audio.size, j.markers.size, j.drawings.size, j.diaries.size,
        )
    }
}
