package io.github.akileshd.communis.core.database.entity

import java.time.LocalDate

/** Light search projection (no full body). [excerpt] is null for filter-only searches. */
data class SearchRow(
    val id: String,
    val title: String?,
    val bodyPrefix: String,
    val coverImageId: String?,
    val defaultCoverKey: String?,
    val accentColor: Int?,
    val experiencedOn: LocalDate,
    val pinned: Boolean,
    val excerpt: String?,
    val opensOn: LocalDate?,
    val unfinished: Boolean = false,
)
