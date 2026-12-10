package io.github.akileshd.communis.domain.model

import io.github.akileshd.communis.core.database.FtsQuery
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQueryTest {
    private val d1: LocalDate = LocalDate.of(2026, 1, 5)
    private val d2: LocalDate = LocalDate.of(2026, 3, 1)

    private fun of(text: String, filters: SearchFilters = SearchFilters()) = SearchQuery.of(text, filters, FtsQuery::build)

    @Test fun blankTextAndNoFiltersIsIdle() {
        assertEquals(SearchQuery.Idle, of(""))
        assertEquals(SearchQuery.Idle, of("   \n"))
    }

    @Test fun textOnlyBindsSanitisedMatchAndNoFilters() =
        assertEquals(SearchQuery.Run("perfect* days*", null, null, null, false, false), of("Perfect Days"))

    @Test fun filtersOnlyBindNullMatch() = assertEquals(
        SearchQuery.Run(null, d1, d2, "f1", pinnedOnly = true, hasPhoto = true),
        of("", SearchFilters(d1, d2, "f1", pinnedOnly = true, hasPhoto = true)),
    )

    @Test fun textAndFiltersCombine() = assertEquals(
        SearchQuery.Run("frieren*", d1, null, null, pinnedOnly = false, hasPhoto = true),
        of("Frieren", SearchFilters(from = d1, hasPhoto = true)),
    )

    @Test fun openEndedRangesAreAllowed() {
        assertEquals(SearchQuery.Run(null, d1, null, null, false, false), of("", SearchFilters(from = d1)))
        assertEquals(SearchQuery.Run(null, null, d2, null, false, false), of("", SearchFilters(to = d2)))
    }

    @Test fun sameDayRangeIsValid() =
        assertEquals(SearchQuery.Run(null, d1, d1, null, false, false), of("", SearchFilters(from = d1, to = d1)))

    @Test fun fromAfterToIsInvalid() {
        assertFalse(SearchFilters(from = d2, to = d1).hasValidRange)
        assertEquals(SearchQuery.InvalidRange, of("anything", SearchFilters(from = d2, to = d1)))
    }

    @Test fun punctuationOnlyTextMatchesNothing() = assertEquals(SearchQuery.NoTerms, of("\"*:()"))

    @Test fun punctuationOnlyTextWithFiltersFallsBackToFilters() =
        assertEquals(SearchQuery.Run(null, null, null, null, true, false), of("***", SearchFilters(pinnedOnly = true)))

    @Test fun emptyFiltersReportEmpty() {
        assertTrue(SearchFilters().isEmpty)
        assertFalse(SearchFilters(hasPhoto = true).isEmpty)
        assertFalse(SearchFilters(folderId = "x").isEmpty)
    }
}
