package io.github.akileshd.communis.feature.backup.auto.domain

import io.github.akileshd.communis.domain.text.BodyPieces
import io.github.akileshd.communis.feature.backup.data.BackupJson
import io.github.akileshd.communis.feature.backup.data.BackupPaths
import io.github.akileshd.communis.feature.backup.data.CountsDto
import io.github.akileshd.communis.feature.backup.data.FileDto
import io.github.akileshd.communis.feature.backup.data.JournalDto
import io.github.akileshd.communis.feature.backup.data.MediaKind
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min
import kotlinx.serialization.Serializable

/** `manifest.json` inside a snapshot (#235). Paths are the Phase 5 ones (`images/<id>`, …), so the kind is in the path. */
@Serializable
data class SnapshotManifestDto(
    val formatVersion: Int,
    val versionCode: Long,
    val schemaVersion: Int,
    val createdAt: Long,
    val beforeRestore: Boolean,
    val counts: CountsDto,
    val fingerprint: String,
    val journal: FileDto,
    val media: List<SnapshotMediaDto>,
    val leftOut: List<LeftOutDto>,
)

/** One media file: its blob, and the size and SHA-256 of what the blob holds (after any downscale). */
@Serializable
data class SnapshotMediaDto(val path: String, val blob: String, val size: Long, val sha256: String)

@Serializable
data class LeftOutDto(val path: String, val reason: String)

enum class LeftOutReason { SEARCH_COVER, VOICE_OFF, OVER_CEILING }

enum class AutoInterval(val hours: Long) { DAILY(24), EVERY_3_DAYS(72), WEEKLY(168) }

/** When a background run may start (#237). */
object AutoSchedule {
    private const val HOUR = 3_600_000L

    /** [updateRunPending]: a new version has started cleanly since the last snapshot. A clock set back counts as due. */
    fun due(nowMillis: Long, lastSnapshotAt: Long?, interval: AutoInterval, updateRunPending: Boolean): Boolean =
        updateRunPending || lastSnapshotAt == null || nowMillis < lastSnapshotAt || nowMillis - lastSnapshotAt >= interval.hours * HOUR
}

/** How a photo is stored in a blob (#238). Pure: the caller encodes and reports the size it got. */
object BackupDownscale {
    const val EDGE = 1600
    const val SMALL_EDGE = 1280
    const val QUALITY = 82
    const val LOW_QUALITY = 70
    const val TARGET_BYTES = 300_000L

    sealed interface Step {
        data object AsIs : Step
        data class Encode(val longEdge: Int, val quality: Int) : Step
    }

    /** The first step for a stored JPEG of [width] x [height] and [bytes]. Never upscales. */
    fun first(width: Int, height: Int, bytes: Long): Step {
        val long = max(width, height)
        return if (long <= EDGE && bytes <= TARGET_BYTES) Step.AsIs else Step.Encode(min(long, EDGE), QUALITY)
    }

    /** What to try after [last] gave [resultBytes]; null keeps that result. */
    fun next(last: Step.Encode, resultBytes: Long): Step.Encode? = when {
        resultBytes <= TARGET_BYTES -> null
        last.quality > LOW_QUALITY -> Step.Encode(last.longEdge, LOW_QUALITY)
        last.longEdge > SMALL_EDGE -> Step.Encode(SMALL_EDGE, LOW_QUALITY)
        else -> null
    }
}

/** "Has the journal changed?" (#237): SHA-256 over the canonical journal and the media it carries. */
object Fingerprint {
    fun of(journal: JournalDto, mediaPaths: Collection<String>): String {
        val canonical = journal.copy(
            entries = journal.entries.sortedBy { it.id },
            drafts = journal.drafts.sortedBy { it.id },
            folders = journal.folders.sortedBy { it.id },
            memberships = journal.memberships.sortedWith(compareBy({ it.entryId }, { it.folderId })),
            images = journal.images.sortedBy { it.id },
            audio = journal.audio.sortedBy { it.id },
            markers = journal.markers.sortedBy { it.id },
            drawings = journal.drawings.sortedBy { it.id },
            diaries = journal.diaries.sortedBy { it.id },
        )
        val sha = MessageDigest.getInstance("SHA-256")
        sha.update(BackupJson.json.encodeToString(JournalDto.serializer(), canonical).toByteArray(Charsets.UTF_8))
        mediaPaths.sorted().forEach { sha.update(("\n" + it).toByteArray(Charsets.UTF_8)) }
        return sha.digest().toHex()
    }
}

/** The 1 GB ceiling (#238). Decimal, as Android's Files app shows sizes. */
object Ceiling {
    const val LIMIT = 1_000_000_000L
    const val WARNING = 800_000_000L

    /** A media file the run would store: [bytes] its blob's size on disk, [order] its entry's day (older drops first). */
    data class Candidate(val path: String, val blob: String, val bytes: Long, val voice: Boolean, val photo: Boolean, val order: Long)

    data class Fit(val kept: List<Candidate>, val dropped: List<Candidate>, val total: Long)

    /**
     * [fixed]: what stays whatever is chosen (key ring, the snapshots kept, the new snapshot, and the
     * blobs the kept snapshots name, [keptBlobs]). Drops voice notes first, then photos, each oldest
     * first, until the folder fits. Null when even that can't fit: text is never left out.
     */
    fun fit(fixed: Long, keptBlobs: Set<String>, candidates: List<Candidate>, limit: Long = LIMIT): Fit? {
        val dropOrder = candidates.filter { it.voice }.sortedWith(compareBy({ it.order }, { it.path })) +
            candidates.filter { it.photo && !it.voice }.sortedWith(compareBy({ it.order }, { it.path }))
        val kept = candidates.toMutableList()
        val dropped = ArrayList<Candidate>()
        fun total() = fixed + kept.filter { it.blob !in keptBlobs }.distinctBy { it.blob }.sumOf { it.bytes }
        var t = total()
        for (c in dropOrder) {
            if (t <= limit) break
            kept.remove(c)
            dropped += c
            t = total()
        }
        return if (t <= limit) Fit(kept, dropped, t) else null
    }
}

/** Which snapshots and blobs go after a run (#235, #237). */
object Rotation {
    const val KEEP = 3

    /** Regular snapshots beyond the newest [KEEP]; the before-restore copy is never counted. */
    fun snapshotsToDelete(names: Collection<String>): List<String> =
        names.filter { AutoNames.isSnapshot(it) && !AutoNames.isBeforeRestore(it) }.sortedDescending().drop(KEEP)

    /** Older before-restore copies: only the newest is kept. */
    fun beforeRestoreToDelete(names: Collection<String>): List<String> =
        names.filter { AutoNames.isBeforeRestore(it) }.sortedDescending().drop(1)

    fun blobsToPrune(blobFiles: Collection<String>, named: Set<String>): List<String> =
        blobFiles.filter { AutoNames.isBlob(it) && it.removeSuffix(".cmb") !in named }
}

/**
 * A snapshot's journal without the media it left out (#239): the entry keeps its words and gets its
 * designed cover, a voice note's line goes, a drawing whose picture is gone goes with it.
 */
object LeftOutStrip {
    fun strip(journal: JournalDto, removed: Set<String>): JournalDto {
        if (removed.isEmpty()) return journal
        fun gone(kind: MediaKind, id: String) = BackupPaths.of(kind, id) in removed
        val drawingsGone = journal.drawings.filter { d ->
            gone(MediaKind.Image, d.renderImageId) || (d.baseImageId?.let { gone(MediaKind.Image, it) } == true) ||
                gone(MediaKind.Strokes, d.strokesFile)
        }
        val imagesGone = journal.images.map { it.id }.filter { gone(MediaKind.Image, it) }.toSet() +
            drawingsGone.flatMap { listOfNotNull(it.renderImageId, it.baseImageId) }
        val audioGone = journal.audio.map { it.id }.filter { gone(MediaKind.Audio, it) }.toSet()
        val tokenGone = imagesGone + drawingsGone.map { it.id }
        fun body(text: String): String {
            val pieces = BodyPieces.parse(text)
            val kept = pieces.filterNot { p ->
                (p is BodyPieces.Piece.Voice && p.id in audioGone) || (p is BodyPieces.Piece.Image && p.token.id in tokenGone)
            }
            return if (kept.size == pieces.size) text else BodyPieces.serialize(kept)
        }
        return journal.copy(
            entries = journal.entries.map { e -> e.copy(body = body(e.body), coverImageId = e.coverImageId?.takeIf { it !in imagesGone }) },
            drafts = journal.drafts.map { d -> d.copy(body = body(d.body), coverImageId = d.coverImageId?.takeIf { it !in imagesGone }) },
            images = journal.images.filter { it.id !in imagesGone },
            audio = journal.audio.filter { it.id !in audioGone },
            markers = journal.markers.filter { it.audioId !in audioGone },
            drawings = journal.drawings - drawingsGone.toSet(),
        )
    }
}
