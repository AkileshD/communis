package io.github.akileshd.communis.core.database

import java.util.Locale

/**
 * Turns free user text into a safe FTS4 MATCH expression: only letter/digit words survive,
 * lower-cased (so AND/OR/NOT/NEAR can't act as operators), each as a prefix term, all ANDed.
 */
object FtsQuery {
    private val word = Regex("""[\p{L}\p{N}]+""")
    const val MAX_TERMS = 16
    const val MAX_TERM_LENGTH = 64

    /** Returns null when [raw] has nothing searchable. */
    fun build(raw: String): String? {
        val terms = word.findAll(raw)
            .map { it.value.take(MAX_TERM_LENGTH).lowercase(Locale.ROOT) }
            .distinct()
            .take(MAX_TERMS)
            .toList()
        if (terms.isEmpty()) return null
        return terms.joinToString(" ") { "$it*" }
    }

    /** Like [build], but every term must match the `title` column (the link sheet, #176 f). */
    fun buildTitles(raw: String): String? = build(raw)?.split(' ')?.joinToString(" ") { "title:$it" }
}
