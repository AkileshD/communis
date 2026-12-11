package io.github.akileshd.communis.feature.search.ui

import androidx.compose.runtime.Immutable
import io.github.akileshd.communis.domain.model.SearchFilters

/** The chips of the Search filter row. */
enum class FilterChipKind { Date, Folder, Pinned, HasPhoto, Clear }

/** One chip as the row draws it: which chip, and whether its filter is on (Clear is never "on"). */
@Immutable
data class FilterChipSlot(val kind: FilterChipKind, val active: Boolean)

/**
 * Order of the Search chip row (DECISIONS.md #117): active chips first in the fixed order
 * Date · Folder · Pinned · Has photo, then Clear (only when something is on), then the inactive
 * chips in the same fixed order. Tap order never matters, so the row is stable for a given set
 * of filters and an active chip can't scroll off-screen at large font sizes.
 */
object FilterChipOrder {
    private val FIXED = listOf(FilterChipKind.Date, FilterChipKind.Folder, FilterChipKind.Pinned, FilterChipKind.HasPhoto)

    fun of(filters: SearchFilters): List<FilterChipSlot> {
        val (on, off) = FIXED.map { FilterChipSlot(it, filters.isOn(it)) }.partition { it.active }
        val clear = if (on.isEmpty()) emptyList() else listOf(FilterChipSlot(FilterChipKind.Clear, active = false))
        return on + clear + off
    }

    private fun SearchFilters.isOn(kind: FilterChipKind): Boolean = when (kind) {
        FilterChipKind.Date -> from != null || to != null
        FilterChipKind.Folder -> folderId != null
        FilterChipKind.Pinned -> pinnedOnly
        FilterChipKind.HasPhoto -> hasPhoto
        FilterChipKind.Clear -> false
    }
}
