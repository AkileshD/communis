package io.github.akileshd.communis.domain.text

/** Display helpers for entry text (DECISIONS.md #19: title optional, falls back to the body). */
object EntryText {
    const val MAX_FALLBACK_TITLE = 80

    /** The title, else the first non-blank line of the plain body (shortened), else null ("Untitled"). */
    fun displayTitle(title: String?, bodyPlain: String): String? {
        title?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val line = bodyPlain.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        if (line.codePointCount(0, line.length) <= MAX_FALLBACK_TITLE) return line
        val cut = line.offsetByCodePoints(0, MAX_FALLBACK_TITLE)
        val head = line.substring(0, cut)
        val wordCut = head.lastIndexOf(' ').takeIf { it > MAX_FALLBACK_TITLE / 2 } ?: head.length
        return head.substring(0, wordCut).trimEnd() + "…"
    }
}
