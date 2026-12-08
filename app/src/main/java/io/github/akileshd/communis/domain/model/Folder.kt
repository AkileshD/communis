package io.github.akileshd.communis.domain.model

import java.time.Instant

/** A user-created collection. Entries can be in several folders (DECISIONS.md #28). */
data class Folder(
    val id: String,
    val name: String,
    val createdAt: Instant,
    val sortOrder: Int,
)
