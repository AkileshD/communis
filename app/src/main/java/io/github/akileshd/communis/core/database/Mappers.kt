package io.github.akileshd.communis.core.database

import io.github.akileshd.communis.core.database.entity.AudioRefEntity
import io.github.akileshd.communis.core.database.entity.DraftEntity
import io.github.akileshd.communis.core.database.entity.VoiceMarkerEntity
import io.github.akileshd.communis.domain.model.AudioRef
import io.github.akileshd.communis.domain.model.VoiceMarker
import io.github.akileshd.communis.core.database.entity.EntryEntity
import io.github.akileshd.communis.core.database.entity.FolderEntity
import io.github.akileshd.communis.core.database.entity.ImageRefEntity
import io.github.akileshd.communis.core.database.entity.SearchRow
import io.github.akileshd.communis.domain.model.Draft
import io.github.akileshd.communis.domain.model.DraftCover
import io.github.akileshd.communis.domain.model.Entry
import io.github.akileshd.communis.domain.model.Folder
import io.github.akileshd.communis.domain.model.ImageRef
import io.github.akileshd.communis.domain.model.SearchResult
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.details.Experience
import io.github.akileshd.communis.domain.details.FavouriteMoment
import io.github.akileshd.communis.domain.details.MomentTime
import io.github.akileshd.communis.domain.details.StampCodec
import io.github.akileshd.communis.domain.model.BuiltInFolder
import io.github.akileshd.communis.domain.model.NewEntryRelations
import java.time.LocalDate

internal fun EntryEntity.toDomain() = Entry(
    id = id,
    title = title,
    body = body,
    bodyPlain = bodyPlain,
    coverImageId = coverImageId,
    defaultCoverKey = defaultCoverKey,
    accentColor = accentColor,
    experiencedOn = experiencedOn,
    createdAt = createdAt,
    updatedAt = updatedAt,
    pinned = pinned,
    pinnedAt = pinnedAt,
    opensOn = opensOn,
    letterReadAt = letterReadAt,
    details = detailsOf(stamps, experience, unfinished, favouriteMomentSec, favouriteMomentNote, diaryId),
    threadId = threadId,
)

/**
 * The marks from their columns (#173). Lenient: an unknown experience reads as not set, a moment
 * out of range is dropped, the stamp codec never throws.
 */
internal fun detailsOf(stamps: String?, experience: String?, unfinished: Boolean, momentSec: Int?, momentNote: String?, diaryId: String? = null) = EntryDetails(
    stamps = StampCodec.decode(stamps),
    experience = Experience.entries.firstOrNull { it.name == experience },
    unfinished = unfinished,
    moment = momentSec?.takeIf { it in 0..MomentTime.MAX_SECONDS }?.let { FavouriteMoment(it, MomentTime.cleanNote(momentNote)) },
    diaryId = diaryId,
)

/** The marks as their columns (#173). */
internal data class DetailsColumns(
    val stamps: String?,
    val experience: String?,
    val unfinished: Boolean,
    val momentSec: Int?,
    val momentNote: String?,
    val diaryId: String?,
)

internal fun EntryDetails.columns() = DetailsColumns(
    stamps = StampCodec.encode(stamps),
    experience = experience?.name,
    unfinished = unfinished,
    momentSec = moment?.seconds?.coerceIn(0, MomentTime.MAX_SECONDS),
    momentNote = moment?.let { MomentTime.cleanNote(it.note) },
    diaryId = diaryId,
)

internal fun io.github.akileshd.communis.core.database.dao.ThreadRow.toDomain() = io.github.akileshd.communis.domain.model.ThreadEntry(
    id = id,
    title = title,
    bodyPrefix = bodyPrefix,
    coverImageId = coverImageId,
    defaultCoverKey = defaultCoverKey,
    accentColor = accentColor,
    experiencedOn = experiencedOn,
)

internal fun FolderEntity.toDomain() = Folder(id = id, name = name, createdAt = createdAt, sortOrder = sortOrder, builtIn = BuiltInFolder.ofKey(builtIn))

internal fun ImageRefEntity.toDomain() = ImageRef(
    id = id,
    source = source,
    width = width,
    height = height,
    mimeType = mimeType,
    byteSize = byteSize,
    createdAt = createdAt,
)

internal fun DraftEntity.toDomain() = Draft(
    id = id,
    entryId = entryId,
    title = title,
    body = body,
    experiencedOn = experiencedOn,
    createdAt = createdAt,
    updatedAt = updatedAt,
    cover = coverImageId?.let { DraftCover(it, coverAccentColor) },
    opensOn = opensOn,
    details = detailsOf(stamps, experience, unfinished, favouriteMomentSec, favouriteMomentNote, diaryId),
    relations = NewEntryRelations(linkToEntryId, inComfortPile),
)

internal fun SearchRow.toDomain(today: LocalDate) = SearchResult(
    id = id,
    title = title,
    bodyPrefix = bodyPrefix,
    coverImageId = coverImageId,
    defaultCoverKey = defaultCoverKey,
    accentColor = accentColor,
    experiencedOn = experiencedOn,
    pinned = pinned,
    excerpt = excerpt,
    opensOn = opensOn?.takeIf { it > today },
    unfinished = unfinished,
)

internal fun AudioRefEntity.toDomain() = AudioRef(
    id = id,
    mimeType = mimeType,
    byteSize = byteSize,
    durationMs = durationMs,
    waveform = waveform.map { it.toInt() and 0xFF },
    source = source,
    createdAt = createdAt,
)

internal fun VoiceMarkerEntity.toDomain() = VoiceMarker(id = id, audioId = audioId, positionMs = positionMs, label = label, createdAt = createdAt)

internal fun io.github.akileshd.communis.core.database.entity.DiaryEntity.toDomain() = io.github.akileshd.communis.domain.model.Diary(
    id = id,
    name = name,
    sortOrder = sortOrder,
    createdAt = createdAt,
    builtIn = io.github.akileshd.communis.domain.model.BuiltInDiary.ofKey(builtIn),
    hidden = hidden,
)
