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
)

internal fun FolderEntity.toDomain() = Folder(id = id, name = name, createdAt = createdAt, sortOrder = sortOrder)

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
