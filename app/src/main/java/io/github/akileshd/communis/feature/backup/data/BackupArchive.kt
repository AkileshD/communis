package io.github.akileshd.communis.feature.backup.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/** Limits checked while reading, never taken from the zip's own headers (DECISIONS.md #196). */
object BackupLimits {
    const val MAX_FILE_BYTES = 16L shl 30
    const val MAX_ZIP_ENTRIES = 200_000
    const val MAX_TOTAL_BYTES = 16L shl 30
    const val MAX_MANIFEST_BYTES = 32L shl 20
    const val MAX_JOURNAL_BYTES = 64L shl 20
    const val MAX_IMAGE_BYTES = 8L shl 20
    const val MAX_AUDIO_BYTES = 20L shl 20
    const val MAX_STROKES_BYTES = 2L shl 20
    const val MAX_ENTRIES = 50_000
    const val MAX_DRAFTS = 5_000
    const val MAX_FOLDERS = 5_000
    const val MAX_IMAGES = 150_000
    const val MAX_AUDIO = 50_000
    const val MAX_MARKERS = 200_000
    const val MAX_DRAWINGS = 50_000
    const val MAX_TITLE = 1_000
    const val MAX_BODY = 1_000_000
}

/** One file of the archive. [kind] decides its folder and its size limit. */
enum class MediaKind(val folder: String, val maxBytes: Long) {
    Image("images", BackupLimits.MAX_IMAGE_BYTES),
    Audio("audio", BackupLimits.MAX_AUDIO_BYTES),
    Strokes("drawings", BackupLimits.MAX_STROKES_BYTES),
}

/** What the reader found wrong. Each maps to one calm line on screen (DESIGN.md → Phase 5). */
sealed class ArchiveException(message: String) : IOException(message) {
    class Damaged(why: String) : ArchiveException(why)
    class TooLarge(why: String) : ArchiveException(why)
    class Newer : ArchiveException("newer format")
}

object BackupPaths {
    const val MANIFEST = "manifest.json"
    const val JOURNAL = "journal.json"
    private val UUID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

    fun isId(value: String): Boolean = UUID.matches(value)

    fun of(kind: MediaKind, id: String): String = "${kind.folder}/$id"

    /** The kind and id of a media path; null for anything else (`..`, absolute, nested, upper case). */
    fun parse(path: String): Pair<MediaKind, String>? {
        val slash = path.indexOf('/')
        if (slash <= 0 || path.indexOf('/', slash + 1) >= 0) return null
        val kind = MediaKind.entries.firstOrNull { it.folder == path.substring(0, slash) } ?: return null
        val id = path.substring(slash + 1)
        return if (isId(id)) kind to id else null
    }
}

/** A media file to write: its zip path and where it is on disk now. */
data class ArchiveSource(val path: String, val file: File)

/** Size, CRC-32 (needed up front for STORED entries) and SHA-256 of a file. */
data class FileFacts(val size: Long, val crc: Long, val sha256: String)

object BackupArchive {
    private const val BUFFER = 64 * 1024

    suspend fun facts(file: File): FileFacts {
        val crc = CRC32()
        val sha = MessageDigest.getInstance("SHA-256")
        var size = 0L
        file.inputStream().use { input ->
            val buf = ByteArray(BUFFER)
            while (true) {
                coroutineContext.ensureActive()
                val n = input.read(buf)
                if (n < 0) break
                crc.update(buf, 0, n)
                sha.update(buf, 0, n)
                size += n
            }
        }
        return FileFacts(size, crc.value, sha.digest().toHex())
    }

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    /**
     * Writes manifest (first), journal, then every media file, STORED with the [facts] computed
     * before. A file that changed since is refused (the export fails rather than lie in its manifest).
     */
    suspend fun write(
        out: OutputStream,
        manifest: ByteArray,
        journal: ByteArray,
        media: List<Pair<ArchiveSource, FileFacts>>,
        onFile: (done: Int) -> Unit,
    ) {
        ZipOutputStream(out).use { zip ->
            zip.setLevel(java.util.zip.Deflater.DEFAULT_COMPRESSION)
            for ((name, bytes) in listOf(BackupPaths.MANIFEST to manifest, BackupPaths.JOURNAL to journal)) {
                zip.putNextEntry(ZipEntry(name).apply { method = ZipEntry.DEFLATED })
                zip.write(bytes)
                zip.closeEntry()
            }
            media.forEachIndexed { i, (source, facts) ->
                coroutineContext.ensureActive()
                zip.putNextEntry(
                    ZipEntry(source.path).apply {
                        method = ZipEntry.STORED
                        size = facts.size
                        compressedSize = facts.size
                        crc = facts.crc
                    },
                )
                val sha = MessageDigest.getInstance("SHA-256")
                var copied = 0L
                source.file.inputStream().use { input ->
                    val buf = ByteArray(BUFFER)
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        sha.update(buf, 0, n)
                        zip.write(buf, 0, n)
                        copied += n
                    }
                }
                if (copied != facts.size || sha.digest().toHex() != facts.sha256) throw IOException("a file changed during the backup")
                zip.closeEntry()
                onFile(i + 1)
            }
        }
    }

    /** The parts read from a backup: the two JSON documents and the media files, now in [dir]. */
    data class Read(val manifest: ByteArray, val journal: ByteArray, val files: Map<String, File>)

    /**
     * Reads the zip in order: `manifest.json` first, parsed by [parseManifest] (which returns the
     * expected files: path → size, sha256), then `journal.json`, then media into [dir]. Every name,
     * size and hash is checked while reading; anything unlisted, repeated, missing or too large fails.
     */
    suspend fun read(
        input: InputStream,
        dir: File,
        parseManifest: (ByteArray) -> Map<String, Pair<Long, String>>,
        onFile: (done: Int, total: Int) -> Unit,
    ): Read {
        dir.mkdirs()
        val zip = ZipInputStream(input)
        var entries = 0
        var total = 0L
        val seen = HashSet<String>()
        var manifest: ByteArray? = null
        var expected: Map<String, Pair<Long, String>> = emptyMap()
        var journal: ByteArray? = null
        val files = LinkedHashMap<String, File>()
        while (true) {
            coroutineContext.ensureActive()
            val entry = zip.nextEntry ?: break
            entries++
            if (entries > BackupLimits.MAX_ZIP_ENTRIES) throw ArchiveException.TooLarge("too many files")
            val name = entry.name
            if (entry.isDirectory || !seen.add(name)) throw ArchiveException.Damaged("bad entry")
            when {
                manifest == null -> {
                    if (name != BackupPaths.MANIFEST) throw ArchiveException.Damaged("manifest not first")
                    val bytes = zip.readBounded(BackupLimits.MAX_MANIFEST_BYTES) { total += it; checkTotal(total) }
                    manifest = bytes
                    expected = parseManifest(bytes)
                }
                journal == null -> {
                    if (name != BackupPaths.JOURNAL) throw ArchiveException.Damaged("journal not second")
                    val want = expected[name] ?: throw ArchiveException.Damaged("journal not listed")
                    val bytes = zip.readBounded(minOf(BackupLimits.MAX_JOURNAL_BYTES, want.first)) { total += it; checkTotal(total) }
                    if (bytes.size.toLong() != want.first || sha256(bytes) != want.second) throw ArchiveException.Damaged("journal hash")
                    journal = bytes
                }
                else -> {
                    val (kind, id) = BackupPaths.parse(name) ?: throw ArchiveException.Damaged("bad path")
                    val want = expected[name] ?: throw ArchiveException.Damaged("unlisted file")
                    if (want.first > kind.maxBytes) throw ArchiveException.TooLarge("file too large")
                    val target = File(dir, "${kind.folder}-$id")
                    val sha = MessageDigest.getInstance("SHA-256")
                    var size = 0L
                    FileOutputStream(target).use { out ->
                        val buf = ByteArray(BUFFER)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = zip.read(buf)
                            if (n < 0) break
                            size += n
                            total += n
                            if (size > want.first) throw ArchiveException.Damaged("file longer than listed")
                            checkTotal(total)
                            sha.update(buf, 0, n)
                            out.write(buf, 0, n)
                        }
                    }
                    if (size != want.first || sha.digest().toHex() != want.second) throw ArchiveException.Damaged("file hash")
                    files[name] = target
                    onFile(files.size, expected.size - 1)
                }
            }
        }
        val m = manifest ?: throw ArchiveException.Damaged("empty")
        val j = journal ?: throw ArchiveException.Damaged("no journal")
        if (files.size != expected.size - 1) throw ArchiveException.Damaged("files missing")
        return Read(m, j, files)
    }

    private fun checkTotal(total: Long) {
        if (total > BackupLimits.MAX_TOTAL_BYTES) throw ArchiveException.TooLarge("too large")
    }

    private fun InputStream.readBounded(max: Long, onRead: (Int) -> Unit): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(BUFFER)
        var size = 0L
        while (true) {
            val n = read(buf)
            if (n < 0) break
            size += n
            if (size > max) throw ArchiveException.TooLarge("document too large")
            onRead(n)
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
