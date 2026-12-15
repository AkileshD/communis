package io.github.akileshd.communis.core.network.update

/**
 * A release version, MAJOR.MINOR.PATCH (DECISIONS.md #203, #206). Parsed from a GitHub tag (`v1.2.3`) or from the
 * installed versionName (`1.2.3`). Each part has one to three digits and no leading zeros; anything else is not a
 * version, so a malformed tag is ignored rather than guessed at.
 */
data class ReleaseVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<ReleaseVersion> {
    override fun compareTo(other: ReleaseVersion): Int = compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private const val PART = """(0|[1-9]\d{0,2})"""
        private val TAG = Regex("""^v$PART\.$PART\.$PART$""")
        private val NAME = Regex("""^$PART\.$PART\.$PART$""")

        /** `v1.10.0` → 1.10.0; null for anything else (no v, leading zeros, four digits, suffixes, spaces). */
        fun parseTag(tag: String): ReleaseVersion? = TAG.matchEntire(tag)?.let(::from)

        /** The installed versionName or a stored version, `1.10.0` → 1.10.0; null for anything else. */
        fun parse(name: String): ReleaseVersion? = NAME.matchEntire(name)?.let(::from)

        /** True when [candidate] is a later release than [installed]. The one comparison the update check uses. */
        fun isNewer(candidate: ReleaseVersion, installed: ReleaseVersion): Boolean = candidate > installed

        private fun from(match: MatchResult): ReleaseVersion {
            val (major, minor, patch) = match.destructured
            return ReleaseVersion(major.toInt(), minor.toInt(), patch.toInt())
        }
    }
}
