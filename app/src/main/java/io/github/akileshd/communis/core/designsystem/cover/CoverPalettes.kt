package io.github.akileshd.communis.core.designsystem.cover

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import io.github.akileshd.communis.domain.model.DefaultCoverKeys

/**
 * Curated default-cover palettes (DECISIONS.md #63). [light] → [mid] → [deep] run from the top
 * corner to the bottom; [ink] is the title colour and must keep AA contrast on [deep].
 * Keys must match [DefaultCoverKeys.ALL]. Provisional colours: tuned after the owner tries them.
 */
@Immutable
data class CoverPalette(val key: String, val light: Color, val mid: Color, val deep: Color, val ink: Color)

object CoverPalettes {
    private val Bone = Color(0xFFF6F0E6)

    private val ALL: Map<String, CoverPalette> = listOf(
        CoverPalette("ember", Color(0xFFE3AE78), Color(0xFFB4532F), Color(0xFF4E1C12), Bone),
        CoverPalette("moss", Color(0xFFB9C29A), Color(0xFF55704A), Color(0xFF1C2B21), Bone),
        CoverPalette("tide", Color(0xFFA9CCC9), Color(0xFF2F6676), Color(0xFF0E2530), Bone),
        CoverPalette("dusk", Color(0xFFDDA58F), Color(0xFF6E4F72), Color(0xFF1F1A33), Bone),
        CoverPalette("clay", Color(0xFFDCC2A6), Color(0xFF9A6A52), Color(0xFF3E271E), Bone),
        CoverPalette("slate", Color(0xFFA7AFB3), Color(0xFF4A545D), Color(0xFF16191D), Bone),
        CoverPalette("ochre", Color(0xFFEAD396), Color(0xFFB2872E), Color(0xFF45300B), Bone),
        CoverPalette("plum", Color(0xFFDDAABB), Color(0xFF7C3B5E), Color(0xFF2B1022), Bone),
    ).associateBy { it.key }

    init {
        check(ALL.keys == DefaultCoverKeys.ALL.toSet()) { "cover palettes out of sync with DefaultCoverKeys" }
    }

    /** Palette for an entry; unknown or missing keys fall back to the entry's deterministic pick. */
    fun forEntry(key: String?, entryId: String): CoverPalette =
        ALL.getValue(DefaultCoverKeys.resolve(key, entryId))
}
