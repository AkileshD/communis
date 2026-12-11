package io.github.akileshd.communis.feature.search

import io.github.akileshd.communis.domain.model.SearchFilters
import io.github.akileshd.communis.feature.search.ui.FilterChipKind
import io.github.akileshd.communis.feature.search.ui.FilterChipKind.Clear
import io.github.akileshd.communis.feature.search.ui.FilterChipKind.Date
import io.github.akileshd.communis.feature.search.ui.FilterChipKind.Folder
import io.github.akileshd.communis.feature.search.ui.FilterChipKind.HasPhoto
import io.github.akileshd.communis.feature.search.ui.FilterChipKind.Pinned
import io.github.akileshd.communis.feature.search.ui.FilterChipOrder
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** DECISIONS.md #117: active chips first (fixed order), then Clear, then the inactive ones. */
class FilterChipOrderTest {
    private fun order(filters: SearchFilters): List<FilterChipKind> = FilterChipOrder.of(filters).map { it.kind }

    private fun active(filters: SearchFilters): List<FilterChipKind> = FilterChipOrder.of(filters).filter { it.active }.map { it.kind }

    @Test fun noFiltersKeepsFixedOrderWithoutClear() {
        assertEquals(listOf(Date, Folder, Pinned, HasPhoto), order(SearchFilters()))
        assertTrue(active(SearchFilters()).isEmpty())
    }

    @Test fun oneActiveChipLeadsThenClear() {
        assertEquals(listOf(HasPhoto, Clear, Date, Folder, Pinned), order(SearchFilters(hasPhoto = true)))
        assertEquals(listOf(HasPhoto), active(SearchFilters(hasPhoto = true)))
    }

    @Test fun severalActiveChipsKeepTheFixedOrder() {
        val filters = SearchFilters(from = LocalDate.of(2026, 1, 1), pinnedOnly = true)
        assertEquals(listOf(Date, Pinned, Clear, Folder, HasPhoto), order(filters))
        assertEquals(listOf(Date, Pinned), active(filters))
    }

    @Test fun everyFilterOnEndsWithClear() {
        val all = SearchFilters(to = LocalDate.of(2026, 3, 1), folderId = "f", pinnedOnly = true, hasPhoto = true)
        assertEquals(listOf(Date, Folder, Pinned, HasPhoto, Clear), order(all))
    }

    @Test fun eitherEndOfTheRangeMakesDateActive() {
        assertEquals(Date, order(SearchFilters(from = LocalDate.of(2026, 1, 1))).first())
        assertEquals(Date, order(SearchFilters(to = LocalDate.of(2026, 1, 1))).first())
    }

    @Test fun clearShownOnlyWhenSomethingIsActiveAndNeverActive() {
        val cases = listOf(
            SearchFilters(),
            SearchFilters(folderId = "f"),
            SearchFilters(pinnedOnly = true, hasPhoto = true),
        )
        cases.forEach { filters ->
            val slots = FilterChipOrder.of(filters)
            assertEquals(!filters.isEmpty, slots.any { it.kind == Clear })
            assertFalse(slots.any { it.kind == Clear && it.active })
            // Each chip appears exactly once.
            assertEquals(slots.size, slots.map { it.kind }.toSet().size)
        }
    }
}
