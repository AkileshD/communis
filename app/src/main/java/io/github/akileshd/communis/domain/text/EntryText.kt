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

    /**
     * The first [max] characters of the body, to show under [displayTitle]. Without a title of its
     * own, the entry's first line is already the heading, so it isn't repeated (unless it was cut).
     */
    fun excerpt(title: String?, bodyPlain: String, max: Int): String {
        val body = bodyPlain.trim()
        if (!title.isNullOrBlank()) return body.take(max)
        val first = body.lineSequence().firstOrNull().orEmpty().trim()
        return (if (displayTitle(null, body) == first) body.substringAfter('\n', "").trim() else body).take(max)
    }

    /** Words in plain text: whitespace-separated runs that contain a letter or digit. */
    fun wordCount(plain: String): Int =
        plain.split(whitespace).count { token -> token.any { it.isLetterOrDigit() } }

    /**
     * The entry view highlight (DECISIONS.md #85): the body's first `>` quote block (consecutive
     * quote lines joined), as plain text without markup; null if there is none or it is blank.
     */
    fun highlight(body: String): String? {
        val blocks = Markdown.parse(body)
        val start = blocks.indexOfFirst { it is Markdown.Block.Quote }
        if (start < 0) return null
        return blocks.drop(start)
            .takeWhile { it is Markdown.Block.Quote }
            .joinToString(" ") { block -> (block as Markdown.Block.Quote).spans.joinToString("") { it.text }.trim() }
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    private val whitespace = Regex("""\s+""")
}
