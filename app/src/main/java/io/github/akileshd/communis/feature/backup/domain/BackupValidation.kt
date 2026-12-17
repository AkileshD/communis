package io.github.akileshd.communis.feature.backup.domain

import io.github.akileshd.communis.domain.model.AudioSource
import io.github.akileshd.communis.domain.model.BuiltInFolder
import io.github.akileshd.communis.domain.model.FolderName
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.feature.backup.data.ArchiveException
import io.github.akileshd.communis.feature.backup.data.BackupJson
import io.github.akileshd.communis.feature.backup.data.BackupLimits
import io.github.akileshd.communis.feature.backup.data.BackupPaths
import io.github.akileshd.communis.feature.backup.data.JournalDto
import io.github.akileshd.communis.feature.backup.data.ManifestDto
import io.github.akileshd.communis.feature.backup.data.MediaKind
import java.time.LocalDate
import java.time.format.DateTimeParseException
import io.github.akileshd.communis.domain.model.BuiltInDiary
import io.github.akileshd.communis.domain.model.DiaryName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * Strict checks of a backup's JSON (DECISIONS.md #192, #196, CLAUDE.md §5): versions, every id a
 * lower-case UUID and unique, every reference resolvable inside the file, sizes within limits, and
 * the file list exactly what the journal needs. Pure; throws [ArchiveException] on the first fault.
 */
object BackupValidation {
    const val FORMAT_VERSION = 1
    const val SCHEMA_VERSION = 8

    /** Oldest schema still read: 7 has no diaries (#233). */
    const val MIN_SCHEMA_VERSION = 7
    private const val SHA_HEX = 64
    private const val MAX_WAVEFORM = 128
    private const val MAX_BYTE = 255
    private const val MAX_STAMPS = 1_000
    private const val MAX_NOTE = 80
    private const val MAX_LABEL = 200
    private const val MAX_COVER_KEY = 100
    private const val MIN_ASPECT = 0.05f
    private const val MAX_ASPECT = 20f
    private val EXPERIENCES = setOf("FIRST", "AGAIN")

    /** Parses the manifest; returns path → (size, sha256) for every other file. */
    fun manifest(bytes: ByteArray): Pair<ManifestDto, Map<String, Pair<Long, String>>> {
        val tree = parse(bytes)
        val dto = decode<ManifestDto>(tree)
        if (dto.formatVersion > FORMAT_VERSION || dto.schemaVersion > SCHEMA_VERSION) throw ArchiveException.Newer()
        if (dto.formatVersion != FORMAT_VERSION || dto.schemaVersion < MIN_SCHEMA_VERSION) damaged("version")
        val counts = (tree as? JsonObject)?.get("counts") as? JsonObject ?: damaged("counts")
        ok(("diaries" in counts) == (dto.schemaVersion >= DIARY_SCHEMA), "counts for this schema")
        if (dto.files.size > BackupLimits.MAX_ZIP_ENTRIES) throw ArchiveException.TooLarge("too many files")
        val files = LinkedHashMap<String, Pair<Long, String>>()
        dto.files.forEach { f ->
            val known = f.path == BackupPaths.JOURNAL || BackupPaths.parse(f.path) != null
            if (!known || f.size < 0 || f.sha256.length != SHA_HEX || f.sha256.any { it !in '0'..'9' && it !in 'a'..'f' }) damaged("file list")
            if (files.put(f.path, f.size to f.sha256) != null) damaged("file listed twice")
        }
        if (BackupPaths.JOURNAL !in files) damaged("journal not listed")
        return dto to files
    }

    /**
     * Parses `journal.json` for [schemaVersion]: a schema 8 file must name every diary field, a
     * schema 7 file none of them (#233), so the defaults never hide a missing field.
     */
    fun journal(bytes: ByteArray, schemaVersion: Int = SCHEMA_VERSION): JournalDto {
        val tree = parse(bytes) as? JsonObject ?: damaged("journal")
        val v8 = schemaVersion >= DIARY_SCHEMA
        ok(("diaries" in tree) == v8, "diaries for this schema")
        listOf("entries", "drafts").forEach { list ->
            (tree[list] as? JsonArray)?.forEach { row -> ok(((row as? JsonObject)?.containsKey("diaryId") ?: false) == v8, "diaryId for this schema") }
        }
        return decode(tree)
    }

    /** Everything about the journal and how it matches [paths] (the media paths in the zip). */
    fun check(manifest: ManifestDto, j: JournalDto, paths: Set<String>) {
        limit(j.entries.size <= BackupLimits.MAX_ENTRIES && j.drafts.size <= BackupLimits.MAX_DRAFTS &&
            j.folders.size <= BackupLimits.MAX_FOLDERS && j.images.size <= BackupLimits.MAX_IMAGES &&
            j.audio.size <= BackupLimits.MAX_AUDIO && j.markers.size <= BackupLimits.MAX_MARKERS &&
            j.drawings.size <= BackupLimits.MAX_DRAWINGS)
        limit(j.diaries.size <= DiaryName.MAX_DIARIES)
        val c = manifest.counts
        ok(c.diaries == j.diaries.size, "diary count")
        ok(c.entries == j.entries.size && c.drafts == j.drafts.size && c.folders == j.folders.size && c.images == j.images.size &&
            c.audio == j.audio.size && c.markers == j.markers.size && c.drawings == j.drawings.size, "counts")

        val images = unique(j.images.map { it.id })
        val audio = unique(j.audio.map { it.id })
        val drawings = unique(j.drawings.map { it.id })
        val entries = unique(j.entries.map { it.id })
        val folders = unique(j.folders.map { it.id })
        val diaries = unique(j.diaries.map { it.id })
        val diaryKeys = HashSet<String>()
        val diaryBuiltIns = HashSet<String>()
        j.diaries.forEach { d ->
            val v = DiaryName.validate(d.name) as? DiaryName.Validation.Valid ?: damaged("diary name")
            ok(diaryKeys.add(v.key), "diary name twice")
            if (d.builtIn != null) ok(BuiltInDiary.ofKey(d.builtIn) != null && diaryBuiltIns.add(d.builtIn), "built-in diary")
            ok(!d.hidden || d.builtIn != null, "hidden user diary")
        }
        unique(j.drafts.map { it.id })
        unique(j.markers.map { it.id })
        val strokes = unique(j.drawings.map { it.strokesFile })
        // A body token names an image or a drawing by id: the two must never be confused.
        ok(images.none { it in drawings }, "image and drawing ids overlap")

        j.images.forEach { ok(ImageSource.entries.any { s -> s.name == it.source }, "image source") }
        j.audio.forEach { a ->
            ok(AudioSource.entries.any { s -> s.name == a.source }, "audio source")
            ok(a.waveform.size <= MAX_WAVEFORM && a.waveform.all { it in 0..MAX_BYTE }, "waveform")
        }
        j.markers.forEach { m ->
            ok(m.audioId in audio && m.positionMs >= 0 && (m.label?.length ?: 0) <= MAX_LABEL, "marker")
        }
        j.drawings.forEach { d ->
            ok(d.renderImageId in images && (d.baseImageId == null || d.baseImageId in images), "drawing images")
            ok(d.aspectRatio.isFinite() && d.aspectRatio in MIN_ASPECT..MAX_ASPECT, "drawing aspect")
        }
        j.entries.forEach { e ->
            text(e.title, e.body)
            date(e.experiencedOn)
            e.opensOn?.let(::date)
            ok(e.coverImageId == null || e.coverImageId in images, "entry cover")
            ok(e.threadId == null || BackupPaths.isId(e.threadId), "thread id")
            marks(e.stamps, e.favouriteMomentSec, e.favouriteMomentNote, e.experience)
            ok((e.defaultCoverKey?.length ?: 0) <= MAX_COVER_KEY, "cover key")
            ok(e.diaryId == null || e.diaryId in diaries, "entry diary")
        }
        val editDrafts = HashSet<String>()
        j.drafts.forEach { d ->
            text(d.title, d.body)
            date(d.experiencedOn)
            d.opensOn?.let(::date)
            ok(d.entryId == null || (d.entryId in entries && editDrafts.add(d.entryId)), "draft entry")
            ok(d.coverImageId == null || d.coverImageId in images, "draft cover")
            ok(d.linkToEntryId == null || BackupPaths.isId(d.linkToEntryId), "draft link")
            marks(d.stamps, d.favouriteMomentSec, d.favouriteMomentNote, d.experience)
            ok(d.diaryId == null || d.diaryId in diaries, "draft diary")
        }
        val keys = HashSet<String>()
        var builtIns = 0
        j.folders.forEach { f ->
            val v = FolderName.validate(f.name) as? FolderName.Validation.Valid ?: damaged("folder name")
            ok(keys.add(v.key), "folder name twice")
            if (f.builtIn != null) {
                ok(BuiltInFolder.ofKey(f.builtIn) != null, "built-in folder")
                builtIns++
            }
        }
        ok(builtIns <= 1, "two Comfort piles")
        val pairs = HashSet<Pair<String, String>>()
        j.memberships.forEach { m -> ok(m.entryId in entries && m.folderId in folders && pairs.add(m.entryId to m.folderId), "membership") }

        val needed = j.images.map { BackupPaths.of(MediaKind.Image, it.id) } +
            j.audio.map { BackupPaths.of(MediaKind.Audio, it.id) } +
            strokes.map { BackupPaths.of(MediaKind.Strokes, it) }
        ok(needed.toSet() == paths, "files don't match the journal")
    }

    private fun text(title: String?, body: String) {
        limit((title?.length ?: 0) <= BackupLimits.MAX_TITLE && body.length <= BackupLimits.MAX_BODY)
    }

    private fun marks(stamps: String?, momentSec: Int?, note: String?, experience: String?) {
        ok((stamps?.length ?: 0) <= MAX_STAMPS, "stamps")
        ok(momentSec == null || momentSec >= 0, "moment")
        ok(note == null || note.codePointCount(0, note.length) <= MAX_NOTE, "moment note")
        ok(experience == null || experience in EXPERIENCES, "experience")
    }

    private fun date(value: String) {
        try {
            LocalDate.parse(value)
        } catch (e: DateTimeParseException) {
            damaged("date")
        }
    }

    private fun unique(ids: List<String>): Set<String> {
        val set = HashSet<String>(ids.size * 2)
        ids.forEach { ok(BackupPaths.isId(it) && set.add(it), "id") }
        return set
    }

    private fun parse(bytes: ByteArray): JsonElement = try {
        BackupJson.json.parseToJsonElement(bytes.toString(Charsets.UTF_8))
    } catch (e: SerializationException) {
        damaged("json")
    } catch (e: IllegalArgumentException) {
        damaged("json")
    }

    private inline fun <reified T> decode(tree: JsonElement): T = try {
        BackupJson.json.decodeFromJsonElement<T>(tree)
    } catch (e: SerializationException) {
        damaged("json")
    } catch (e: IllegalArgumentException) {
        damaged("json")
    }

    /** The schema that added diaries (#233). */
    private const val DIARY_SCHEMA = 8

    private fun ok(condition: Boolean, why: String) {
        if (!condition) damaged(why)
    }

    private fun limit(condition: Boolean) {
        if (!condition) throw ArchiveException.TooLarge("over a limit")
    }

    private fun damaged(why: String): Nothing = throw ArchiveException.Damaged(why)
}
