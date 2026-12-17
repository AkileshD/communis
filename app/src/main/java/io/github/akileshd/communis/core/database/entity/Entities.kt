package io.github.akileshd.communis.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.akileshd.communis.domain.model.AudioSource
import io.github.akileshd.communis.domain.model.ImageSource
import java.time.Instant
import java.time.LocalDate

@Entity(
    tableName = "image_refs",
)
data class ImageRefEntity(
    @PrimaryKey val id: String,
    val source: ImageSource,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val byteSize: Long,
    val createdAt: Instant,
)

@Entity(
    tableName = "entries",
    foreignKeys = [
        ForeignKey(
            entity = ImageRefEntity::class,
            parentColumns = ["id"],
            childColumns = ["coverImageId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = DiaryEntity::class,
            parentColumns = ["id"],
            childColumns = ["diaryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index("coverImageId"),
        Index("experiencedOn"),
        Index("createdAt"),
        Index("pinned", "pinnedAt"),
        Index("threadId"),
        Index("diaryId"),
    ],
)
data class EntryEntity(
    @PrimaryKey val id: String,
    val title: String?,
    val body: String,
    val bodyPlain: String,
    val coverImageId: String?,
    val defaultCoverKey: String?,
    val accentColor: Int?,
    val experiencedOn: LocalDate,
    val createdAt: Instant,
    val updatedAt: Instant,
    val pinned: Boolean,
    val pinnedAt: Instant?,
    /** v6 (DECISIONS.md #160): a letter to later; kept out of lists until this date. */
    val opensOn: LocalDate? = null,
    /** v6: when the letter was first opened on or after [opensOn]. */
    val letterReadAt: Instant? = null,
    /** v7 (DECISIONS.md #166, #173): the stamp list, written by StampCodec; null when none. */
    val stamps: String? = null,
    /** v7 (#167): entries sharing this id are one thread. */
    val threadId: String? = null,
    /** v7 (#168): the favourite moment in whole seconds. */
    val favouriteMomentSec: Int? = null,
    /** v7: its note, ≤ 80 characters. */
    val favouriteMomentNote: String? = null,
    /** v7 (#169): `FIRST` or `AGAIN`, null when not set. Read leniently (unknown → not set). */
    val experience: String? = null,
    /** v7 (#170). */
    @ColumnInfo(defaultValue = "0") val unfinished: Boolean = false,
    /** v7 (#174): stamp words + moment note, for FTS only; never counted as words. */
    val detailsPlain: String? = null,
    /** v8 (#233): the diary it is in; SET NULL when that diary is deleted. Never indexed. */
    val diaryId: String? = null,
)

/** External-content FTS4 index over entries (DECISIONS.md #30); Room keeps it in sync with triggers. */
@Fts4(contentEntity = EntryEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "entries_fts")
data class EntryFtsEntity(
    val title: String?,
    val bodyPlain: String,
    /** v7 (#174). */
    val detailsPlain: String?,
)

@Entity(
    tableName = "folders",
    indices = [Index("sortOrder"), Index("nameKey", unique = true), Index("builtIn", unique = true)],
)
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** NFC-normalised, lower-cased [name]; unique so names can't repeat ignoring case. */
    val nameKey: String,
    val createdAt: Instant,
    val sortOrder: Int,
    /** v7 (#171): `COMFORT` for the Comfort pile; null for the user's own folders. Unique. */
    val builtIn: String? = null,
)

/** A diary (schema v8, #233). [builtIn]: ANIME_MANGA, MOVIES, TV or BOOKS for the four the app keeps. */
@Entity(
    tableName = "diaries",
    indices = [Index("nameKey", unique = true), Index("builtIn", unique = true), Index("sortOrder")],
)
data class DiaryEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** NFC-normalised, lower-cased [name]; unique among diaries. */
    val nameKey: String,
    val builtIn: String?,
    /** Only built-ins can be hidden; their entries keep [EntryEntity.diaryId]. */
    @ColumnInfo(defaultValue = "0") val hidden: Boolean,
    val sortOrder: Int,
    val createdAt: Instant,
)

/**
 * An unfinished entry, autosaved by the editor (DECISIONS.md #61). [entryId] null = a new entry;
 * otherwise unsaved edits to that entry (at most one draft per entry; deleted with the entry).
 * Kept out of `entries` so lists, FTS and search never see drafts.
 */
@Entity(
    tableName = "drafts",
    foreignKeys = [
        ForeignKey(
            entity = EntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["entryId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ImageRefEntity::class,
            parentColumns = ["id"],
            childColumns = ["coverImageId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = EntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["linkToEntryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = DiaryEntity::class,
            parentColumns = ["id"],
            childColumns = ["diaryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("entryId", unique = true), Index("updatedAt"), Index("coverImageId"), Index("linkToEntryId"), Index("diaryId")],
)
data class DraftEntity(
    @PrimaryKey val id: String,
    val entryId: String?,
    val title: String?,
    val body: String,
    val experiencedOn: LocalDate,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** v3 (DECISIONS.md #111): a cover chosen before saving (share, paste, web). */
    val coverImageId: String? = null,
    /** v3: that cover's accent colour, computed at import. */
    val coverAccentColor: Int? = null,
    /** v6 (#160): the date of a letter being written. */
    val opensOn: LocalDate? = null,
    /** v7 (#173): the marks being set, as on [EntryEntity]. */
    val stamps: String? = null,
    val favouriteMomentSec: Int? = null,
    val favouriteMomentNote: String? = null,
    val experience: String? = null,
    @ColumnInfo(defaultValue = "0") val unfinished: Boolean = false,
    /** v7 (#167, #175): a new entry's chosen link, made on save; SET NULL if that entry goes. */
    val linkToEntryId: String? = null,
    /** v7 (#175): a new entry's In Comfort pile switch, applied on save. */
    @ColumnInfo(defaultValue = "0") val inComfortPile: Boolean = false,
    /** v8 (#233): the diary being chosen, applied on save; SET NULL if that diary goes. */
    val diaryId: String? = null,
)

/** Many-to-many entry <-> folder (DECISIONS.md #28). */
@Entity(
    tableName = "entry_folder_cross_ref",
    primaryKeys = ["entryId", "folderId"],
    foreignKeys = [
        ForeignKey(
            entity = EntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["entryId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("folderId")],
)
data class EntryFolderCrossRef(
    val entryId: String,
    val folderId: String,
)

/** A stored voice note file (schema v4, DECISIONS.md #122–#124). [waveform]: ≤ 128 amplitude bytes. */
@Entity(tableName = "audio_refs")
data class AudioRefEntity(
    @PrimaryKey val id: String,
    val mimeType: String,
    val byteSize: Long,
    val durationMs: Long,
    val waveform: ByteArray,
    val source: AudioSource,
    val createdAt: Instant,
) {
    // ByteArray needs content equality for a data class.
    override fun equals(other: Any?): Boolean = other is AudioRefEntity && id == other.id && mimeType == other.mimeType &&
        byteSize == other.byteSize && durationMs == other.durationMs && waveform.contentEquals(other.waveform) &&
        source == other.source && createdAt == other.createdAt

    override fun hashCode(): Int = id.hashCode() * 31 + waveform.contentHashCode()
}

/** A timestamp on a voice note (#125); deleted with its audio. */
@Entity(
    tableName = "voice_markers",
    foreignKeys = [
        ForeignKey(
            entity = AudioRefEntity::class,
            parentColumns = ["id"],
            childColumns = ["audioId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("audioId")],
)
data class VoiceMarkerEntity(
    @PrimaryKey val id: String,
    val audioId: String,
    val positionMs: Long,
    val label: String?,
    val createdAt: Instant,
)

/**
 * Which entry's body holds which voice note (#126). Rewritten with every entry save. RESTRICT on the
 * audio: audio still named here can't be deleted, so the sweep can never unlink a note in use.
 */
@Entity(
    tableName = "entry_audio_cross_ref",
    primaryKeys = ["entryId", "audioId"],
    foreignKeys = [
        ForeignKey(entity = EntryEntity::class, parentColumns = ["id"], childColumns = ["entryId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = AudioRefEntity::class, parentColumns = ["id"], childColumns = ["audioId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("audioId")],
)
data class EntryAudioCrossRef(val entryId: String, val audioId: String)

/** Same for drafts; rewritten with every draft save, gone with the draft. */
@Entity(
    tableName = "draft_audio_cross_ref",
    primaryKeys = ["draftId", "audioId"],
    foreignKeys = [
        ForeignKey(entity = DraftEntity::class, parentColumns = ["id"], childColumns = ["draftId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = AudioRefEntity::class, parentColumns = ["id"], childColumns = ["audioId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("audioId")],
)
data class DraftAudioCrossRef(val draftId: String, val audioId: String)

/**
 * Which images an entry's body uses (schema v5, DECISIONS.md #139): inline images directly, and a
 * drawing's render and base. Rewritten with every entry save; RESTRICT on the image like audio.
 */
@Entity(
    tableName = "entry_image_cross_ref",
    primaryKeys = ["entryId", "imageId"],
    foreignKeys = [
        ForeignKey(entity = EntryEntity::class, parentColumns = ["id"], childColumns = ["entryId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ImageRefEntity::class, parentColumns = ["id"], childColumns = ["imageId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("imageId")],
)
data class EntryImageCrossRef(val entryId: String, val imageId: String)

/** Same for drafts; rewritten with every draft save, gone with the draft. */
@Entity(
    tableName = "draft_image_cross_ref",
    primaryKeys = ["draftId", "imageId"],
    foreignKeys = [
        ForeignKey(entity = DraftEntity::class, parentColumns = ["id"], childColumns = ["draftId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ImageRefEntity::class, parentColumns = ["id"], childColumns = ["imageId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("imageId")],
)
data class DraftImageCrossRef(val draftId: String, val imageId: String)

/**
 * An editable drawing (schema v5, #142). Its strokes live in `filesDir/drawings/<strokesFile>`;
 * [renderImageId] is the flattened picture (replaced on every edit), [baseImageId] the untouched
 * photo it was drawn on (null for a blank page). Both RESTRICT: images a drawing names stay.
 */
@Entity(
    tableName = "drawings",
    foreignKeys = [
        ForeignKey(entity = ImageRefEntity::class, parentColumns = ["id"], childColumns = ["baseImageId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = ImageRefEntity::class, parentColumns = ["id"], childColumns = ["renderImageId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("baseImageId"), Index("renderImageId")],
)
data class DrawingEntity(
    @PrimaryKey val id: String,
    val baseImageId: String?,
    val renderImageId: String,
    val aspectRatio: Float,
    val strokesFile: String,
    val strokeCount: Int,
    val createdAt: Instant,
    val updatedAt: Instant,
)
