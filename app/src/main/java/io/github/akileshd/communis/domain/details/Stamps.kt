package io.github.akileshd.communis.domain.details

import java.util.Locale

/**
 * The designed stamp set (DECISIONS.md #166): small words, never ratings. [key] is what the codec
 * stores; [word] is the English word, used for search (#176 b) and as the default label.
 */
enum class FixedStamp(val key: String, val word: String) {
    MOVED("MOVED", "Moved me"),
    LAUGHED("LAUGHED", "Laughed"),
    CRIED("CRIED", "Cried"),
    COMFORTING("COMFORTING", "Comforting"),
    UNSETTLING("UNSETTLING", "Unsettling"),
    BEAUTIFUL("BEAUTIFUL", "Beautiful"),
    SLOW_BURN("SLOW_BURN", "Slow burn"),
    STAYED("STAYED", "Stayed with me"),
    ;

    companion object {
        fun ofKey(key: String): FixedStamp? = entries.firstOrNull { it.key == key }

        fun ofWord(word: String): FixedStamp? = entries.firstOrNull { it.word.lowercase(Locale.ROOT) == word.lowercase(Locale.ROOT) }
    }
}

/** One stamp on an entry: from the designed set, or the user's own word. */
sealed interface Stamp {
    /** What search indexes and what makes two stamps the same (ignoring case). */
    val word: String

    data class Fixed(val stamp: FixedStamp) : Stamp {
        override val word: String get() = stamp.word
    }

    data class Custom(override val word: String) : Stamp
}

/** Stamp rules (#166, #176): at most [MAX_PER_ENTRY], no duplicates ignoring case, own words 1–[MAX_WORD] characters. */
object Stamps {
    const val MAX_PER_ENTRY = 5
    const val MAX_WORD = 24
    const val MAX_SUGGESTIONS = 8

    private val controlOrBreak = Regex("""[\p{Cc}\p{Zl}\p{Zp}]""")
    private val spaces = Regex("""\s+""")

    /** One line, trimmed, runs of spaces collapsed; null when blank or longer than [MAX_WORD] code points. */
    fun cleanWord(raw: String): String? {
        val word = raw.replace(controlOrBreak, " ").replace(spaces, " ").trim()
        if (word.isEmpty() || word.codePointCount(0, word.length) > MAX_WORD) return null
        return word
    }

    /** The user's own word as a stamp; a word equal to a fixed stamp's becomes that stamp (#176 b). */
    fun own(raw: String): Stamp? {
        val word = cleanWord(raw) ?: return null
        return FixedStamp.ofWord(word)?.let { Stamp.Fixed(it) } ?: Stamp.Custom(word)
    }

    private fun Stamp.key(): String = word.lowercase(Locale.ROOT)

    fun contains(stamps: List<Stamp>, stamp: Stamp): Boolean = stamps.any { it.key() == stamp.key() }

    sealed interface AddResult {
        data class Added(val stamps: List<Stamp>) : AddResult

        /** Already there (ignoring case): nothing changes. */
        data object Duplicate : AddResult

        /** The 6th stamp: refused (#166). */
        data object Full : AddResult
    }

    fun add(stamps: List<Stamp>, stamp: Stamp): AddResult = when {
        contains(stamps, stamp) -> AddResult.Duplicate
        stamps.size >= MAX_PER_ENTRY -> AddResult.Full
        else -> AddResult.Added(stamps + stamp)
    }

    fun remove(stamps: List<Stamp>, stamp: Stamp): List<Stamp> = stamps.filterNot { it.key() == stamp.key() }

    /** Tap on a stamp: off if it is there, else added (or refused when full). */
    fun toggle(stamps: List<Stamp>, stamp: Stamp): AddResult =
        if (contains(stamps, stamp)) AddResult.Added(remove(stamps, stamp)) else add(stamps, stamp)

    /** Keeps the first of each word (ignoring case) and at most [MAX_PER_ENTRY], in order. */
    fun normalise(stamps: List<Stamp>): List<Stamp> {
        val seen = HashSet<String>()
        return stamps.filter { seen.add(it.key()) }.take(MAX_PER_ENTRY)
    }

    /**
     * Own words used before, to offer again: [recent] holds entries' stamp lists, newest first.
     * Distinct ignoring case, at most [MAX_SUGGESTIONS], leaving out what [current] already has.
     */
    fun suggestions(recent: List<List<Stamp>>, current: List<Stamp> = emptyList()): List<String> {
        val taken = current.mapTo(HashSet()) { it.key() }
        val seen = HashSet<String>()
        return recent.asSequence()
            .flatten()
            .filterIsInstance<Stamp.Custom>()
            .filter { it.key() !in taken && seen.add(it.key()) }
            .map { it.word }
            .take(MAX_SUGGESTIONS)
            .toList()
    }
}

/**
 * The one codec for `entries.stamps` / `drafts.stamps` (#173, #176 c): `s1:` then items joined by
 * `|`, each `f:<KEY>` or `c:<word>` with `%`, `|`, CR and LF percent-escaped. Reading never throws:
 * another version or a broken item reads as nothing, unknown keys are dropped, words are re-checked.
 */
object StampCodec {
    private const val PREFIX = "s1:"
    private const val SEP = '|'

    /** Null for an empty list (stored as NULL). */
    fun encode(stamps: List<Stamp>): String? {
        val clean = Stamps.normalise(stamps)
        if (clean.isEmpty()) return null
        return PREFIX + clean.joinToString(SEP.toString()) { stamp ->
            when (stamp) {
                is Stamp.Fixed -> "f:" + stamp.stamp.key
                is Stamp.Custom -> "c:" + escape(stamp.word)
            }
        }
    }

    fun decode(stored: String?): List<Stamp> {
        if (stored == null || !stored.startsWith(PREFIX)) return emptyList()
        val items = stored.substring(PREFIX.length).split(SEP)
        val out = ArrayList<Stamp>(minOf(items.size, Stamps.MAX_PER_ENTRY))
        for (item in items) {
            val stamp = when {
                item.startsWith("f:") -> FixedStamp.ofKey(item.substring(2))?.let { Stamp.Fixed(it) }
                item.startsWith("c:") -> unescape(item.substring(2))?.let { Stamps.own(it) }
                else -> null
            }
            if (stamp != null) out += stamp
        }
        return Stamps.normalise(out)
    }

    private fun escape(word: String): String = buildString(word.length) {
        for (c in word) {
            when (c) {
                '%' -> append("%25")
                '|' -> append("%7C")
                '\r' -> append("%0D")
                '\n' -> append("%0A")
                else -> append(c)
            }
        }
    }

    /** Null for a broken escape: the item is dropped, never guessed at. */
    private fun unescape(text: String): String? {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c != '%') {
                out.append(c)
                i++
                continue
            }
            if (i + 2 > text.lastIndex) return null
            when (text.substring(i + 1, i + 3).uppercase(Locale.ROOT)) {
                "25" -> out.append('%')
                "7C" -> out.append('|')
                "0D" -> out.append('\r')
                "0A" -> out.append('\n')
                else -> return null
            }
            i += 3
        }
        return out.toString()
    }
}
