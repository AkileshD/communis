package io.github.akileshd.communis.domain.model

/**
 * Keys of the curated default-cover palettes (DECISIONS.md #63). Stored in
 * [Entry.defaultCoverKey]; the colours themselves live in core/designsystem. Keys are persisted:
 * never rename or remove one (unknown keys fall back to [forId] at draw time).
 */
object DefaultCoverKeys {
    val ALL: List<String> = listOf("ember", "moss", "tide", "dusk", "clay", "slate", "ochre", "plum")

    /** Deterministic pick from the entry id; String.hashCode is specified, so stable across runs. */
    fun forId(id: String): String = ALL[Math.floorMod(id.hashCode(), ALL.size)]

    fun resolve(key: String?, id: String): String = key?.takeIf { it in ALL } ?: forId(id)
}
