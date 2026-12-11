package io.github.akileshd.communis.domain.text

/**
 * Media tokens in the Markdown body (DECISIONS.md #126): a voice note is a line of its own that is
 * exactly `[[voice:<uuid>]]`. Anything else (a token inside other text, a malformed id) is plain
 * text. Ownership is kept in cross-ref tables, filled from [voiceIds] on every save.
 */
object BodyTokens {
    private val voiceLine = Regex("""^\[\[voice:([0-9a-fA-F-]{36})]]$""")

    fun voiceToken(id: String): String {
        require(voiceLine.matches("[[voice:$id]]")) { "invalid audio id" }
        return "[[voice:$id]]"
    }

    /** The audio id if [line] is exactly a voice token, else null. */
    fun voiceIdOf(line: String): String? = voiceLine.matchEntire(line)?.groupValues?.get(1)

    fun isTokenLine(line: String): Boolean = voiceIdOf(line) != null

    /** Every voice id in [body], in order, without repeats. */
    fun voiceIds(body: String): List<String> = body.lineSequence().mapNotNull(::voiceIdOf).distinct().toList()
}

/**
 * The editor's view of a body (DECISIONS.md #126): text pieces with voice notes between them. It
 * always starts and ends with a [Piece.Text], and voice notes are always separated by one, so the
 * editor shows a text field before, between and after every voice block.
 *
 * Serialising joins the pieces with newlines and skips empty text pieces, so a voice token is
 * always on its own line. [parse] then [serialize] returns the body unchanged, except that a run
 * of only blank lines directly between two tokens collapses.
 */
object BodyPieces {
    sealed interface Piece {
        data class Text(val text: String) : Piece
        data class Voice(val id: String) : Piece
    }

    fun parse(body: String): List<Piece> {
        val out = mutableListOf<Piece>()
        val lines = mutableListOf<String>()
        fun flush() {
            out += Piece.Text(lines.joinToString("\n"))
            lines.clear()
        }
        body.split('\n').forEach { line ->
            val id = BodyTokens.voiceIdOf(line)
            if (id != null) {
                flush()
                out += Piece.Voice(id)
            } else {
                lines += line
            }
        }
        flush()
        return out
    }

    fun serialize(pieces: List<Piece>): String = pieces.mapNotNull { p ->
        when (p) {
            is Piece.Text -> p.text.takeIf { it.isNotEmpty() }
            is Piece.Voice -> BodyTokens.voiceToken(p.id)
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
    fun insertVoice(body: String, index: Int, cursor: Int, id: String): Pair<String, Int> {
        val pieces = parse(body).toMutableList()
        val piece = pieces.getOrNull(index) as? Piece.Text ?: return insertVoice(body, pieces.lastIndex, Int.MAX_VALUE, id)
        val at = cursor.coerceIn(0, piece.text.length)
        val before = piece.text.substring(0, at).removeSuffix("\n")
        val after = piece.text.substring(at).removePrefix("\n")
        pieces[index] = Piece.Text(before)
        pieces.add(index + 1, Piece.Voice(id))
        pieces.add(index + 2, Piece.Text(after))
        return serialize(pieces) to index + 2
    }

    /** Removes voice note [id] (every occurrence), joining the text around it. */
    fun removeVoice(body: String, id: String): String {
        val kept = mutableListOf<Piece>()
        parse(body).forEach { p ->
            if (p is Piece.Voice && p.id == id) return@forEach
            val last = kept.lastOrNull()
            if (p is Piece.Text && last is Piece.Text) {
                kept[kept.lastIndex] = Piece.Text(listOf(last.text, p.text).filter { it.isNotEmpty() }.joinToString("\n"))
            } else {
                kept += p
            }
        }
        return serialize(kept)
    }

}
