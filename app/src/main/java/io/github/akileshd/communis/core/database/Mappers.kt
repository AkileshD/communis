package io.github.akileshd.communis.core.database

import io.github.akileshd.communis.core.database.entity.DraftEntity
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
)

internal fun SearchRow.toDomain() = SearchResult(
    id = id,
    title = title,
    bodyPrefix = bodyPrefix,
    coverImageId = coverImageId,
    defaultCoverKey = defaultCoverKey,
    accentColor = accentColor,
    experiencedOn = experiencedOn,
    pinned = pinned,
    excerpt = excerpt,
)
