package io.github.akileshd.communis.domain.text

/**
 * Parser for the provisional Markdown subset (DECISIONS.md #20): **bold** / __bold__,
 * *italic* / _italic_, `> ` block quotes and `- ` / `* ` / `+ ` bullets. Everything else is text.
 * Same markers as [PlainText], so search and display agree.
 */
object Markdown {
    data class Span(val text: String, val bold: Boolean = false, val italic: Boolean = false)

    sealed interface Block {
        data class Paragraph(val spans: List<Span>) : Block
        data class Quote(val spans: List<Span>) : Block
        data class Bullet(val spans: List<Span>) : Block

        /** A voice note token on its own line (#126); rendered as a voice block, or nothing if unknown. */
        data class Voice(val audioId: String) : Block

        /** An inline image or drawing token on its own line (#136); drawn by its layout, or nothing if unknown. */
        data class Image(val token: io.github.akileshd.communis.domain.model.ImageToken) : Block
        data object Blank : Block
    }

    private val quotePrefix = Regex("""^\s*(>\s?)+""")
    private val listPrefix = Regex("""^\s*[-*+]\s+""")
    private val bold = Regex("""(\*\*|__)(?=\S)(.+?)(?<=\S)\1""")
    private val italicStar = Regex("""(?<![\p{L}\p{N}*])\*(?=\S)(.+?)(?<=\S)\*(?![\p{L}\p{N}*])""")
    private val italicUnderscore = Regex("""(?<![\p{L}\p{N}_])_(?=\S)(.+?)(?<=\S)_(?![\p{L}\p{N}_])""")

    fun parse(markdown: String): List<Block> = markdown.lines().map { line ->
        when {
            line.isBlank() -> Block.Blank
            BodyTokens.voiceIdOf(line) != null -> Block.Voice(BodyTokens.voiceIdOf(line).orEmpty())
            BodyTokens.imageOf(line) != null -> Block.Image(requireNotNull(BodyTokens.imageOf(line)))
            quotePrefix.containsMatchIn(line) -> Block.Quote(inline(line.replace(quotePrefix, "")))
            listPrefix.containsMatchIn(line) -> Block.Bullet(inline(line.replace(listPrefix, "")))
            else -> Block.Paragraph(inline(line))
        }
    }

    fun inline(text: String): List<Span> = merge(spans(text, bold = false, italic = false))

    private fun spans(text: String, bold: Boolean, italic: Boolean): List<Span> {
        if (text.isEmpty()) return emptyList()
        val candidates = listOfNotNull(
            this.bold.find(text)?.let { it to Kind.BOLD },
            italicStar.find(text)?.let { it to Kind.ITALIC },
            italicUnderscore.find(text)?.let { it to Kind.ITALIC },
        )
        val (match, kind) = candidates.minByOrNull { it.first.range.first } ?: return listOf(Span(text, bold, italic))
        val inner = if (kind == Kind.BOLD) match.groupValues[2] else match.groupValues[1]
        return buildList {
            if (match.range.first > 0) add(Span(text.substring(0, match.range.first), bold, italic))
            addAll(spans(inner, bold || kind == Kind.BOLD, italic || kind == Kind.ITALIC))
            addAll(spans(text.substring(match.range.last + 1), bold, italic))
        }
    }

    private fun merge(spans: List<Span>): List<Span> = spans.fold(mutableListOf()) { acc, s ->
        val last = acc.lastOrNull()
        if (last != null && last.bold == s.bold && last.italic == s.italic) {
            acc[acc.lastIndex] = last.copy(text = last.text + s.text)
        } else {
            acc += s
        }
        acc
    }

    private enum class Kind { BOLD, ITALIC }
}

/** Pure text edits behind the editor's formatting controls. Selections are [start, end) offsets. */
object MarkdownEdit {
    data class Result(val text: String, val selectionStart: Int, val selectionEnd: Int)

    /** Wraps the selection in [marker] (e.g. "**"), or unwraps it if already wrapped. */
    fun toggleInline(text: String, start: Int, end: Int, marker: String): Result {
        val s = start.coerceIn(0, text.length)
        val e = end.coerceIn(s, text.length)
        val m = marker.length
        val wrapped = s >= m && e + m <= text.length &&
            text.substring(s - m, s) == marker && text.substring(e, e + m) == marker
        return if (wrapped) {
            Result(text.substring(0, s - m) + text.substring(s, e) + text.substring(e + m), s - m, e - m)
        } else {
            Result(text.substring(0, s) + marker + text.substring(s, e) + marker + text.substring(e), s + m, e + m)
        }
    }

    /** Adds [prefix] (e.g. "> " or "- ") to every line touched by the selection, or removes it if all have it. */
    fun toggleLinePrefix(text: String, start: Int, end: Int, prefix: String): Result {
        val s = start.coerceIn(0, text.length)
        val e = end.coerceIn(s, text.length)
        val lineStart = text.lastIndexOf('\n', s - 1).let { if (it < 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', e).let { if (it < 0) text.length else it }
        val lines = text.substring(lineStart, lineEnd).split('\n')
        val remove = lines.all { it.startsWith(prefix) }
        val changed = lines.map { if (remove) it.removePrefix(prefix) else prefix + it }
        val delta = if (remove) -prefix.length else prefix.length
        val newText = text.substring(0, lineStart) + changed.joinToString("\n") + text.substring(lineEnd)
        val newStart = (s + delta).coerceAtLeast(lineStart)
        val newEnd = (e + delta * lines.size).coerceAtLeast(newStart)
        return Result(newText, newStart, newEnd)
    }
}
