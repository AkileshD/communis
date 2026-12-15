package io.github.akileshd.communis.core.designsystem

import io.github.akileshd.communis.core.designsystem.component.EmptyStateRules
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** DECISIONS.md #213: an empty state offers at most one action, and only where it helps. */
class EmptyStateRulesTest {
    @Test fun emptyHomeOffersWriteWhenNoDraft() {
        assertTrue(EmptyStateRules.homeOffersWrite(hasEntries = false, hasDraft = false))
    }

    @Test fun emptyHomeWithADraftLeavesTheActionToKeepWriting() {
        assertFalse(EmptyStateRules.homeOffersWrite(hasEntries = false, hasDraft = true))
    }

    @Test fun homeWithEntriesOffersNothing() {
        assertFalse(EmptyStateRules.homeOffersWrite(hasEntries = true, hasDraft = false))
        assertFalse(EmptyStateRules.homeOffersWrite(hasEntries = true, hasDraft = true))
    }

    @Test fun noResultsOffersClearFiltersOnlyWithAFilterOn() {
        assertTrue(EmptyStateRules.searchOffersClearFilters(noResults = true, filtersOn = true))
        assertFalse(EmptyStateRules.searchOffersClearFilters(noResults = true, filtersOn = false))
        assertFalse(EmptyStateRules.searchOffersClearFilters(noResults = false, filtersOn = true))
    }
}
