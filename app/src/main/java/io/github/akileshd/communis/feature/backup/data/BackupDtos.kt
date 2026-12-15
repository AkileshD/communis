package io.github.akileshd.communis.feature.backup.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The backup's JSON, v1 (DECISIONS.md #192, #193). Explicit DTOs, never the Room entities, so the
 * file format can't drift with the schema. Every field is required (no defaults), unknown keys are
 * refused. Instants are epoch millis, dates ISO-8601 (`2026-12-15`). Derived data (bodyPlain,
 * detailsPlain, cross-refs, image sizes, audio sizes and durations, stroke counts) is not here.
 */
object BackupJson {
    val json: Json = Json {
        ignoreUnknownKeys = false
        encodeDefaults = true
        explicitNulls = true
        isLenient = false
        allowSpecialFloatingPointValues = false
        prettyPrint = false
    }
}

@Serializable
data class ManifestDto(
    val formatVersion: Int,
    val appVersion: String,
    val schemaVersion: Int,
    val createdAt: Long,
    val counts: CountsDto,
    val files: List<FileDto>,
)

@Serializable
data class CountsDto(
    val entries: Int,
    val drafts: Int,
    val folders: Int,
    val images: Int,
    val audio: Int,
    val markers: Int,
    val drawings: Int,
)

/** Every file in the zip but `manifest.json` itself: `journal.json`, `images/…`, `audio/…`, `drawings/…`. */
@Serializable
data class FileDto(val path: String, val size: Long, val sha256: String)

@Serializable
data class JournalDto(
    val entries: List<EntryDto>,
    val drafts: List<DraftDto>,
    val folders: List<FolderDto>,
    val memberships: List<MembershipDto>,
    val images: List<ImageDto>,
    val audio: List<AudioDto>,
    val markers: List<MarkerDto>,
    val drawings: List<DrawingDto>,
)

@Serializable
data class EntryDto(
    val id: String,
    val title: String?,
    val body: String,
    val coverImageId: String?,
    val defaultCoverKey: String?,
    val accentColor: Int?,
    val experiencedOn: String,
    val createdAt: Long,
    val updatedAt: Long,
    val pinned: Boolean,
    val pinnedAt: Long?,
    val opensOn: String?,
    val letterReadAt: Long?,
    val stamps: String?,
    val threadId: String?,
    val favouriteMomentSec: Int?,
    val favouriteMomentNote: String?,
    val experience: String?,
    val unfinished: Boolean,
)

@Serializable
data class DraftDto(
    val id: String,
    val entryId: String?,
    val title: String?,
    val body: String,
    val experiencedOn: String,
    val createdAt: Long,
    val updatedAt: Long,
    val coverImageId: String?,
    val coverAccentColor: Int?,
    val opensOn: String?,
    val stamps: String?,
    val favouriteMomentSec: Int?,
    val favouriteMomentNote: String?,
    val experience: String?,
    val unfinished: Boolean,
    val linkToEntryId: String?,
    val inComfortPile: Boolean,
)

@Serializable
data class FolderDto(val id: String, val name: String, val createdAt: Long, val sortOrder: Int, val builtIn: String?)

@Serializable
data class MembershipDto(val entryId: String, val folderId: String)

@Serializable
data class ImageDto(val id: String, val source: String, val createdAt: Long)

/** [waveform]: ≤ 128 amplitudes 0–255 (display only, kept as recorded). */
@Serializable
data class AudioDto(val id: String, val source: String, val createdAt: Long, val waveform: List<Int>)

@Serializable
data class MarkerDto(val id: String, val audioId: String, val positionMs: Long, val label: String?, val createdAt: Long)

@Serializable
data class DrawingDto(
    val id: String,
    val baseImageId: String?,
    val renderImageId: String,
    val aspectRatio: Float,
    val strokesFile: String,
    val createdAt: Long,
    val updatedAt: Long,
)
