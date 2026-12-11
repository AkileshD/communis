package io.github.akileshd.communis.domain.text

/**
 * Strips the provisional Markdown subset (DECISIONS.md #20: bold, italic, block quote, bulleted
 * list) to plain text for full-text search. Anything else is already plain text and is kept.
 */
object PlainText {
    private val quotePrefix = Regex("""^\s*(>\s?)+""")
    private val listPrefix = Regex("""^\s*[-*+]\s+""")
    private val bold = Regex("""(\*\*|__)(?=\S)(.+?)(?<=\S)\1""")
    private val italicStar = Regex("""(?<![\p{L}\p{N}*])\*(?=\S)(.+?)(?<=\S)\*(?![\p{L}\p{N}*])""")
    private val italicUnderscore = Regex("""(?<![\p{L}\p{N}_])_(?=\S)(.+?)(?<=\S)_(?![\p{L}\p{N}_])""")

    /** Search excerpts mark matches with these (SearchExcerpt); they must never occur in stored text. */
    private val excerptMarkers = Regex("""[\u0002\u0003]""")

    /** Media token lines (#126) are dropped; everything else keeps its line. */
    fun fromMarkdown(markdown: String): String =
        markdown.replace(excerptMarkers, "").lineSequence().filterNot(BodyTokens::isTokenLine).joinToString("\n") { line ->
            var text = line.replace(quotePrefix, "")
            text = text.replace(listPrefix, "")
            text = text.replace(bold, "$2")
            text = text.replace(italicStar, "$1")
            text.replace(italicUnderscore, "$1")
        }

    /**
     * What is stored in `bodyPlain` and indexed (ARCHITECTURE.md → Data model): the plain body,
     * then each non-blank marker label (#125), then each image caption (#136), one per line, in the
     * order given.
     */
    fun forIndex(markdown: String, markerLabels: List<String>, captions: List<String> = emptyList()): String {
        val extra = (markerLabels + captions).map { it.replace(excerptMarkers, "").trim() }.filter { it.isNotEmpty() }
        val plain = fromMarkdown(markdown)
        return (listOf(plain).filter { it.isNotEmpty() } + extra).joinToString("\n")
    }
}
