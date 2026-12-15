package io.github.akileshd.communis.core.designsystem.component

/**
 * When an empty state offers its one action (DECISIONS.md #213). Pure, so it is unit-tested; the
 * screens only draw what this decides.
 */
object EmptyStateRules {
    /**
     * Home with no entries offers "Write your first entry", unless a draft exists: then Keep
     * writing is already the action, and a second way to start writing would compete with it.
     */
    fun homeOffersWrite(hasEntries: Boolean, hasDraft: Boolean): Boolean = !hasEntries && !hasDraft

    /** "Nothing matches." offers Clear filters only when a filter is on; clearing the text is the field's own button. */
    fun searchOffersClearFilters(noResults: Boolean, filtersOn: Boolean): Boolean = noResults && filtersOn
}
