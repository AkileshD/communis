package io.github.akileshd.communis.domain.text

import io.github.akileshd.communis.domain.model.ImageLayout
import io.github.akileshd.communis.domain.model.ImageToken

/**
 * Media tokens in the Markdown body. Each is a line of its own:
 * - a voice note, exactly `[[voice:<uuid>]]` (DECISIONS.md #126);
 * - an inline image or drawing, `[[image:<uuid>|<layout>|<caption>]]` (#136). The layout is one of
 *   [ImageLayout] (unknown → auto); the caption is optional, ≤ [MAX_CAPTION] characters and
 *   percent-escaped by [escapeCaption] so it can never contain `|`, `]` or a line break.
 * Anything else (a token inside other text, a malformed id) is plain text. Ownership is kept in
 * cross-ref tables, filled from these ids on every save.
 */
object BodyTokens {
    const val MAX_CAPTION = 140

    private val voiceLine = Regex("""^\[\[voice:([0-9a-fA-F-]{36})]]$""")

    /** id, then an optional `|layout`, then an optional `|caption` (escaped: no `|`, `]`, CR or LF). */
    private val imageLine = Regex("""^\[\[image:([0-9a-fA-F-]{36})(?:\|([^|\]\r\n]*)(?:\|([^|\]\r\n]*))?)?]]$""")
    private val uuid = Regex("[0-9a-fA-F-]{36}")
    private const val IMAGE_PREFIX = "[[image:"
    private const val VOICE_PREFIX = "[[voice:"

    fun voiceToken(id: String): String {
        require(voiceLine.matches("[[voice:$id]]")) { "invalid audio id" }
        return "[[voice:$id]]"
    }

    /** The audio id if [line] is exactly a voice token, else null. */
    fun voiceIdOf(line: String): String? =
        if (line.startsWith(VOICE_PREFIX)) voiceLine.matchEntire(line)?.groupValues?.get(1) else null

    /** The image token line for [token]; the caption is cleaned ([cleanCaption]) and escaped. */
    fun imageToken(token: ImageToken): String {
        require(uuid.matches(token.id)) { "invalid image id" }
        val caption = cleanCaption(token.caption)?.let(::escapeCaption)
        return buildString {
            append(IMAGE_PREFIX).append(token.id).append('|').append(token.layout.key)
            if (caption != null) append('|').append(caption)
            append("]]")
        }
    }

    /** The image token if [line] is exactly one, else null. Hostile captions are decoded then cleaned. */
    fun imageOf(line: String): ImageToken? {
        if (!line.startsWith(IMAGE_PREFIX)) return null
        val m = imageLine.matchEntire(line) ?: return null
        val layout = ImageLayout.fromKey(m.groups[2]?.value)
        val caption = m.groups[3]?.value?.let { cleanCaption(unescapeCaption(it)) }
        return ImageToken(m.groupValues[1], layout, caption)
    }

    fun isTokenLine(line: String): Boolean = voiceIdOf(line) != null || imageOf(line) != null

    /** Every voice id in [body], in order, without repeats. */
    fun voiceIds(body: String): List<String> = body.lineSequence().mapNotNull(::voiceIdOf).distinct().toList()

    /** Every image token in [body], in order (repeats kept: each line is one picture). */
    fun images(body: String): List<ImageToken> = body.lineSequence().mapNotNull(::imageOf).toList()

    /** Every image or drawing id in [body], in order, without repeats. */
    fun imageIds(body: String): List<String> = images(body).map { it.id }.distinct()

    /** Pictures in [body] that count towards the per-entry limit (#138): every image token line. */
    fun imageCount(body: String): Int = images(body).size

    /**
     * Trims, turns line breaks and other control characters into spaces, collapses runs of
     * spaces, and cuts to [MAX_CAPTION] characters (code points). Blank → null.
     */
    fun cleanCaption(caption: String?): String? {
        if (caption == null) return null
        val flat = buildString(caption.length) {
            var space = false
            caption.forEach { c ->
                val s = c.isWhitespace() || c.isISOControl()
                if (s) {
                    if (!space && isNotEmpty()) append(' ')
                } else {
                    append(c)
                }
                space = s
            }
        }.trim()
        if (flat.isEmpty()) return null
        if (flat.codePointCount(0, flat.length) <= MAX_CAPTION) return flat
        return flat.substring(0, flat.offsetByCodePoints(0, MAX_CAPTION)).trimEnd()
    }

    /** `%` → `%25`, `|` → `%7C`, `]` → `%5D`, LF → `%0A`, CR → `%0D`; nothing else changes. */
    fun escapeCaption(caption: String): String = buildString(caption.length) {
        caption.forEach { c ->
            when (c) {
                '%' -> append("%25")
                '|' -> append("%7C")
                ']' -> append("%5D")
                '\n' -> append("%0A")
                '\r' -> append("%0D")
                else -> append(c)
            }
        }
    }

    /** Reverses [escapeCaption]. Any other `%` sequence is kept literally (never an error). */
    fun unescapeCaption(escaped: String): String = buildString(escaped.length) {
        var i = 0
        while (i < escaped.length) {
            val c = escaped[i]
            if (c == '%' && i + 2 < escaped.length) {
                val decoded = when (escaped.substring(i + 1, i + 3).uppercase()) {
                    "25" -> '%'
                    "7C" -> '|'
                    "5D" -> ']'
                    "0A" -> '\n'
                    "0D" -> '\r'
                    else -> null
                }
                if (decoded != null) {
                    append(decoded)
                    i += 3
                    continue
                }
            }
            append(c)
            i++
        }
    }
}

/**
 * The editor's view of a body (DECISIONS.md #126, #136): text pieces with media blocks (voice notes
 * and images) between them. It always starts and ends with a [Piece.Text], and blocks are always
 * separated by one, so the editor shows a text field before, between and after every block.
 *
 * Serialising joins the pieces with newlines and skips empty text pieces, so a token is always on
 * its own line. [parse] then [serialize] returns the body unchanged, except that a run of only
 * blank lines directly between two tokens collapses.
 */
object BodyPieces {
    sealed interface Piece {
        data class Text(val text: String) : Piece
        data class Voice(val id: String) : Piece
        data class Image(val token: ImageToken) : Piece
    }

    fun parse(body: String): List<Piece> {
        val out = mutableListOf<Piece>()
        val lines = mutableListOf<String>()
        fun flush() {
            out += Piece.Text(lines.joinToString("\n"))
            lines.clear()
        }
        body.split('\n').forEach { line ->
            val voice = BodyTokens.voiceIdOf(line)
            val image = if (voice == null) BodyTokens.imageOf(line) else null
            when {
                voice != null -> {
                    flush()
                    out += Piece.Voice(voice)
                }
                image != null -> {
                    flush()
                    out += Piece.Image(image)
                }
                else -> lines += line
            }
        }
        flush()
        return out
    }

    fun serialize(pieces: List<Piece>): String = pieces.mapNotNull { p ->
        when (p) {
            is Piece.Text -> p.text.takeIf { it.isNotEmpty() }
            is Piece.Voice -> BodyTokens.voiceToken(p.id)
            is Piece.Image -> BodyTokens.imageToken(p.token)
        }
    }.joinToString("\n")

    /** Replaces the text of piece [index] (must be a [Piece.Text]). */
    fun replaceText(body: String, index: Int, text: String): String {
        val pieces = parse(body).toMutableList()
        require(pieces.getOrNull(index) is Piece.Text) { "not a text piece" }
        pieces[index] = Piece.Text(text)
        return serialize(pieces)
    }

    /**
     * Inserts voice note [id] into text piece [index] at [cursor]: the text splits there and the
     * token goes on its own line between the halves (one newline at the split is absorbed).
     * Returns the new body and the index of the text piece after the voice note.
     */
    fun insertVoice(body: String, index: Int, cursor: Int, id: String): Pair<String, Int> =
        insertBlocks(body, index, cursor, listOf(Piece.Voice(id)))

    /**
     * Inserts [tokens] (in order, each on its own line, adjacent so pairs group) into text piece
     * [index] at [cursor]. Returns the new body and the index of the text piece after the last one.
     */
    fun insertImages(body: String, index: Int, cursor: Int, tokens: List<ImageToken>): Pair<String, Int> =
        insertBlocks(body, index, cursor, tokens.map { Piece.Image(it) })

    private fun insertBlocks(body: String, index: Int, cursor: Int, blocks: List<Piece>): Pair<String, Int> {
        val pieces = parse(body).toMutableList()
        if (blocks.isEmpty()) return serialize(pieces) to index
        val piece = pieces.getOrNull(index) as? Piece.Text ?: return insertBlocks(body, pieces.lastIndex, Int.MAX_VALUE, blocks)
        val at = cursor.coerceIn(0, piece.text.length)
        val before = piece.text.substring(0, at).removeSuffix("\n")
        val after = piece.text.substring(at).removePrefix("\n")
        pieces[index] = Piece.Text(before)
        var i = index + 1
        blocks.forEachIndexed { n, block ->
            pieces.add(i++, block)
            if (n < blocks.lastIndex) pieces.add(i++, Piece.Text(""))
        }
        pieces.add(i, Piece.Text(after))
        return serialize(pieces) to i
    }

    /** Removes voice note [id] (every occurrence), joining the text around it. */
    fun removeVoice(body: String, id: String): String = removeWhere(body) { it is Piece.Voice && it.id == id }

    /** Replaces the image at piece [index] with [token]. Unchanged if [index] isn't an image. */
    fun replaceImage(body: String, index: Int, token: ImageToken): String {
        val pieces = parse(body).toMutableList()
        if (pieces.getOrNull(index) !is Piece.Image) return body
        pieces[index] = Piece.Image(token)
        return serialize(pieces)
    }

    /** Removes the image at piece [index] only, joining the text around it. */
    fun removeImageAt(body: String, index: Int): String {
        val pieces = parse(body)
        if (pieces.getOrNull(index) !is Piece.Image) return body
        var n = -1
        return removeWhere(body) { n++; n == index }
    }

    private fun removeWhere(body: String, drop: (Piece) -> Boolean): String {
        val kept = mutableListOf<Piece>()
        parse(body).forEach { p ->
            if (drop(p)) return@forEach
            val last = kept.lastOrNull()
            if (p is Piece.Text && last is Piece.Text) {
                kept[kept.lastIndex] = Piece.Text(listOf(last.text, p.text).filter { it.isNotEmpty() }.joinToString("\n"))
            } else {
                kept += p
            }
        }
        return serialize(kept)
    }

    /**
     * Moves the image at piece [index] one step up or down (#136, open #51): past the nearest
     * non-blank line above or below it (a line of text, or another token). Returns the new body and
     * the piece index the image now has, or null if it can't move that way.
     */
    fun moveImage(body: String, index: Int, up: Boolean): Pair<String, Int>? {
        val pieces = parse(body)
        if (pieces.getOrNull(index) !is Piece.Image) return null
        // Work on the serialised lines: the image is the k-th token line.
        val normal = serialize(pieces)
        val lines = normal.split('\n').toMutableList()
        val tokenOrdinal = pieces.take(index).count { it !is Piece.Text }
        val from = lines.indices.filter { BodyTokens.isTokenLine(lines[it]) }.getOrNull(tokenOrdinal) ?: return null
        val step = if (up) -1 else 1
        var to = from + step
        while (to in lines.indices && lines[to].isBlank()) to += step
        if (to !in lines.indices) return null
        val line = lines.removeAt(from)
        lines.add(to, line)
        val moved = lines.joinToString("\n")
        // Find the piece index of the moved line.
        val newOrdinal = lines.take(to).count { BodyTokens.isTokenLine(it) }
        val newPieces = parse(moved)
        var seen = -1
        val newIndex = newPieces.indexOfFirst { p -> if (p !is Piece.Text) seen++; p !is Piece.Text && seen == newOrdinal }
        return serialize(newPieces) to newIndex
    }
}
