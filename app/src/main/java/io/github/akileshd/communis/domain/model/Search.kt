package io.github.akileshd.communis.domain.model

import java.time.LocalDate

/**
 * Search v1 filters (DECISIONS.md #107). Every filter is optional; an empty [SearchFilters] means
 * "no filters". Dates are "experienced on", inclusive at both ends.
 */
data class SearchFilters(
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    /** One folder, or null for any. */
    val folderId: String? = null,
    val pinnedOnly: Boolean = false,
    /** Only entries with a user image cover (not a designed cover). */
    val hasPhoto: Boolean = false,
) {
    val isEmpty: Boolean get() = from == null && to == null && folderId == null && !pinnedOnly && !hasPhoto

    /** from ≤ to when both are set. */
    val hasValidRange: Boolean get() = from == null || to == null || !from.isAfter(to)
}

/** One search hit: a light projection, never the full body. */
data class SearchResult(
    val id: String,
    val title: String?,
    /** The first characters of the plain body, for the title fallback and the excerpt without text. */
    val bodyPrefix: String,
    val coverImageId: String?,
    val defaultCoverKey: String?,
    val accentColor: Int?,
    val experiencedOn: LocalDate,
    val pinned: Boolean,
    /**
     * With a text query: a short FTS snippet of the body whose matched terms are wrapped in
     * [SearchExcerpt.MATCH_START] / [SearchExcerpt.MATCH_END]. Null for filter-only searches.
     */
    val excerpt: String?,
    /** Set only for a letter still waiting (#160): search finds it and says when it opens. */
    val opensOn: LocalDate? = null,
    /** The Unfinished mark (#170), shown in the meta line. */
    val unfinished: Boolean = false,
)

/** Exactly what the search queries bind, derived from the user's text and filters. */
sealed interface SearchQuery {
    /** Blank text and no filters: show the idle state, never "every entry". */
    data object Idle : SearchQuery

    /** from > to. */
    data object InvalidRange : SearchQuery

    /** Text that has no searchable words, with no filters: nothing can match. */
    data object NoTerms : SearchQuery

    data class Run(
        /** Sanitised FTS4 expression (FtsQuery), or null for a filter-only search. */
        val match: String?,
        val from: LocalDate?,
        val to: LocalDate?,
        val folderId: String?,
        val pinnedOnly: Boolean,
        val hasPhoto: Boolean,
    ) : SearchQuery

    companion object {
        /** [sanitise] turns free text into a safe MATCH expression or null (FtsQuery.build). */
        fun of(text: String, filters: SearchFilters, sanitise: (String) -> String?): SearchQuery {
            if (!filters.hasValidRange) return InvalidRange
            val hasText = text.isNotBlank()
            if (!hasText && filters.isEmpty) return Idle
            val match = if (hasText) sanitise(text) else null
            // Text the sanitiser rejects entirely (only punctuation) matches nothing; with filters on,
            // fall back to the filters alone so the chips still do something visible.
            if (hasText && match == null && filters.isEmpty) return NoTerms
            return Run(match, filters.from, filters.to, filters.folderId, filters.pinnedOnly, filters.hasPhoto)
        }
    }
}

/** The FTS snippet's match markers (control characters that can't occur in stored plain text). */
object SearchExcerpt {
    const val MATCH_START = '\u0002'
    const val MATCH_END = '\u0003'

    /** A run of excerpt text; [matched] runs are the user's search terms. */
    data class Segment(val text: String, val matched: Boolean)

    /**
     * Splits a marked snippet into plain and matched runs. Unbalanced or nested markers never
     * throw: a stray end marker is dropped, and an unclosed start marks the rest as matched.
     * Line breaks become spaces so the excerpt stays on one line.
     */
    fun parse(marked: String): List<Segment> {
        val out = mutableListOf<Segment>()
        val run = StringBuilder()
        var matched = false
        fun flush() {
            if (run.isNotEmpty()) {
                val text = run.toString()
                val last = out.lastOrNull()
                if (last != null && last.matched == matched) out[out.lastIndex] = last.copy(text = last.text + text)
                else out += Segment(text, matched)
                run.clear()
            }
        }
        for (c in marked) {
            when (c) {
                MATCH_START -> if (!matched) { flush(); matched = true }
                MATCH_END -> if (matched) { flush(); matched = false }
                '\n', '\r' -> run.append(' ')
                else -> run.append(c)
            }
        }
        flush()
        return out
    }
}
